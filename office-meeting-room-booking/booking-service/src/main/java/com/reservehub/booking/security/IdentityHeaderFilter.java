package com.reservehub.booking.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Trusts X-User-Email / X-User-Name / X-User-Role only because api-gateway is the sole network
 * path into this service and sanitizes those headers before forwarding. Also threads the
 * X-Request-Id (set by the gateway) into MDC for correlated log lines.
 */
@Component
public class IdentityHeaderFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String MDC_REQUEST_ID = "requestId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = request.getHeader(REQUEST_ID_HEADER);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        MDC.put(MDC_REQUEST_ID, requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);

        String email = request.getHeader("X-User-Email");
        String name = request.getHeader("X-User-Name");
        String role = request.getHeader("X-User-Role");
        if (email != null && role != null) {
            CurrentUserContext.set(new RequestPrincipal(email, name, role));
        }

        try {
            chain.doFilter(request, response);
        } finally {
            CurrentUserContext.clear();
            MDC.remove(MDC_REQUEST_ID);
        }
    }
}
