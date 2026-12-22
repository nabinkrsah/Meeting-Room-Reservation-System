package com.reservehub.gateway.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.JwtException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Single choke point for identity on every request: validates the HS256 JWT, strips any
 * client-supplied X-User-* headers, and injects the verified identity so downstream services
 * never have to trust the browser directly.
 *
 * Implemented as a plain WebFilter (not a Spring Cloud Gateway GlobalFilter) because
 * GlobalFilters only run for requests that match a configured Route. /api/auth/logout has no
 * route — it is served locally by AuthController — so a GlobalFilter would never see it and
 * logout would ship completely unauthenticated. A WebFilter runs in the WebFlux pipeline before
 * any handler is selected, covering both gateway-routed and locally-handled paths.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class JwtAuthenticationWebFilter implements WebFilter {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthenticationWebFilter.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TYPE_BASE = "https://errors.internal/gateway/";

    private static final List<String> PUBLIC_PATHS = List.of(
            "/api/auth/login",
            "/api/auth/register"
    );

    private final JwtService jwtService;

    public JwtAuthenticationWebFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getURI().getPath();
        String requestId = resolveRequestId(request);

        ServerHttpRequest.Builder mutated = request.mutate()
                .header("X-Request-Id", requestId)
                .headers(headers -> {
                    headers.remove("X-User-Email");
                    headers.remove("X-User-Name");
                    headers.remove("X-User-Role");
                });

        if (HttpMethod.OPTIONS.equals(request.getMethod()) || isPublic(path)) {
            ServerWebExchange mutatedExchange = exchange.mutate().request(mutated.build()).build();
            mutatedExchange.getResponse().getHeaders().add("X-Request-Id", requestId);
            return chain.filter(mutatedExchange);
        }

        String authorization = request.getHeaders().getFirst("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return writeProblem(exchange, HttpStatus.UNAUTHORIZED, "unauthorized",
                    "Missing or malformed Authorization header", requestId);
        }

        String token = authorization.substring("Bearer ".length()).trim();
        JwtClaims claims;
        try {
            claims = jwtService.parseToken(token);
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("JWT validation failed: {}", ex.getClass().getSimpleName());
            return writeProblem(exchange, HttpStatus.UNAUTHORIZED, "unauthorized",
                    "Invalid or expired access token", requestId);
        }

        if (claims.email() == null || claims.role() == null) {
            return writeProblem(exchange, HttpStatus.UNAUTHORIZED, "unauthorized",
                    "Token is missing required identity claims", requestId);
        }

        if (!isRoleAllowed(request.getMethod(), path, request.getQueryParams().getFirst("scope"), claims.role())) {
            return writeProblem(exchange, HttpStatus.FORBIDDEN, "forbidden",
                    "Your role does not permit this action", requestId);
        }

        mutated.header("X-User-Email", claims.email())
                .header("X-User-Name", claims.name() == null ? "" : claims.name())
                .header("X-User-Role", claims.role());

        ServerWebExchange mutatedExchange = exchange.mutate().request(mutated.build()).build();
        mutatedExchange.getResponse().getHeaders().add("X-Request-Id", requestId);
        return chain.filter(mutatedExchange);
    }

    private boolean isPublic(String path) {
        return PUBLIC_PATHS.contains(path) || path.startsWith("/actuator/");
    }

    /** Defense-in-depth role gating at the edge; backend services independently re-enforce this. */
    private boolean isRoleAllowed(HttpMethod method, String path, String scope, String role) {
        boolean isAdmin = "OFFICE_ADMIN".equalsIgnoreCase(role);
        if (HttpMethod.POST.equals(method) && "/api/rooms".equals(path)) {
            return isAdmin;
        }
        if (HttpMethod.GET.equals(method) && "/api/bookings".equals(path) && "LOCATION".equalsIgnoreCase(scope)) {
            return isAdmin;
        }
        return true;
    }

    private String resolveRequestId(ServerHttpRequest request) {
        String existing = request.getHeaders().getFirst("X-Request-Id");
        return (existing == null || existing.isBlank()) ? UUID.randomUUID().toString() : existing;
    }

    private Mono<Void> writeProblem(ServerWebExchange exchange, HttpStatus status, String typeSuffix,
                                     String detail, String requestId) {
        ServerHttpResponse response = exchange.getResponse();
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.valueOf("application/problem+json"));
        response.getHeaders().add("X-Request-Id", requestId);

        Map<String, Object> body = Map.of(
                "type", TYPE_BASE + typeSuffix,
                "title", status.getReasonPhrase(),
                "status", status.value(),
                "detail", detail,
                "instance", exchange.getRequest().getURI().getPath(),
                "requestId", requestId,
                "timestamp", Instant.now().toString()
        );

        byte[] bytes;
        try {
            bytes = MAPPER.writeValueAsBytes(body);
        } catch (Exception e) {
            bytes = ("{\"detail\":\"" + detail + "\"}").getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }
}
