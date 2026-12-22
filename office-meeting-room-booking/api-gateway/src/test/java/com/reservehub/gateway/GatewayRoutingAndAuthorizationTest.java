package com.reservehub.gateway;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.reservehub.gateway.security.JwtService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

/**
 * Proves the gateway's GlobalFilter — not WireMock, not the route itself — is what decides
 * whether a request reaches a backend service, by stubbing room-catalog-service and asserting
 * both the HTTP result and what WireMock actually received.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class GatewayRoutingAndAuthorizationTest {

    @Container
    static PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("auth_db")
            .withUsername("auth_app")
            .withPassword("auth_dev_password");

    static WireMockServer wireMockServer;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        wireMockServer = new WireMockServer(0);
        wireMockServer.start();
        registry.add("spring.cloud.gateway.routes[0].id", () -> "room-catalog-rooms");
        registry.add("spring.cloud.gateway.routes[0].uri", () -> "http://localhost:" + wireMockServer.port());
        registry.add("spring.cloud.gateway.routes[0].predicates[0]", () -> "Path=/api/rooms/**");
        registry.add("spring.cloud.gateway.routes[1].id", () -> "room-catalog-locations");
        registry.add("spring.cloud.gateway.routes[1].uri", () -> "http://localhost:" + wireMockServer.port());
        registry.add("spring.cloud.gateway.routes[1].predicates[0]", () -> "Path=/api/locations");
    }

    @AfterAll
    static void stopWireMock() {
        if (wireMockServer != null) {
            wireMockServer.stop();
        }
    }

    @BeforeEach
    void resetStubs() {
        wireMockServer.resetAll();
        wireMockServer.stubFor(get(urlPathEqualTo("/api/locations"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody("[]")));
        wireMockServer.stubFor(post(urlEqualTo("/api/rooms"))
                .willReturn(aResponse().withStatus(201).withHeader("Content-Type", "application/json").withBody("{}")));
    }

    @Autowired
    WebTestClient webTestClient;

    @Autowired
    JwtService jwtService;

    @Test
    void requestWithoutTokenIsRejectedBeforeReachingBackend() {
        webTestClient.get().uri("/api/locations")
                .exchange()
                .expectStatus().isUnauthorized();

        wireMockServer.verify(0, anyRequestedFor(urlPathEqualTo("/api/locations")));
    }

    @Test
    void requestWithValidTokenIsForwardedWithTrustedIdentityHeaders() {
        String token = jwtService.generateToken("employee@demo.internal", "Alex Rivera", "EMPLOYEE");

        webTestClient.get().uri("/api/locations")
                .header("Authorization", "Bearer " + token)
                .header("X-User-Email", "attacker@evil.com")
                .header("X-User-Role", "OFFICE_ADMIN")
                .exchange()
                .expectStatus().isOk();

        wireMockServer.verify(1, anyRequestedFor(urlPathEqualTo("/api/locations"))
                .withHeader("X-User-Email", com.github.tomakehurst.wiremock.client.WireMock.equalTo("employee@demo.internal"))
                .withHeader("X-User-Role", com.github.tomakehurst.wiremock.client.WireMock.equalTo("EMPLOYEE")));
    }

    @Test
    void employeeCannotCreateRoomThroughGateway() {
        String token = jwtService.generateToken("employee@demo.internal", "Alex Rivera", "EMPLOYEE");

        webTestClient.post().uri("/api/rooms")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isForbidden();

        wireMockServer.verify(0, postRequestedFor(urlEqualTo("/api/rooms")));
    }

    @Test
    void adminCanCreateRoomThroughGateway() {
        String token = jwtService.generateToken("admin@demo.internal", "Jordan Lee", "OFFICE_ADMIN");

        webTestClient.post().uri("/api/rooms")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isCreated();

        wireMockServer.verify(1, postRequestedFor(urlEqualTo("/api/rooms")));
    }

    @Test
    void malformedTokenIsRejected() {
        webTestClient.get().uri("/api/locations")
                .header("Authorization", "Bearer not-a-real-jwt")
                .exchange()
                .expectStatus().isUnauthorized();
    }
}
