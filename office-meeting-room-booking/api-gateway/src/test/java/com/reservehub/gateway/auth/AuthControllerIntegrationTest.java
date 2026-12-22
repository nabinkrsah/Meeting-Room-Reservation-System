package com.reservehub.gateway.auth;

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

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthControllerIntegrationTest {

    @Container
    static PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("auth_db")
            .withUsername("auth_app")
            .withPassword("auth_dev_password");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    WebTestClient webTestClient;

    @Test
    void seededDemoEmployeeCanLogin() {
        webTestClient.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"employee@demo.internal","password":"Employee@123"}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.accessToken").isNotEmpty()
                .jsonPath("$.user.role").isEqualTo("EMPLOYEE");
    }

    @Test
    void seededDemoAdminCanLogin() {
        webTestClient.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"admin@demo.internal","password":"Admin@123"}
                        """)
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.user.role").isEqualTo("OFFICE_ADMIN");
    }

    @Test
    void wrongPasswordReturns401() {
        webTestClient.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"employee@demo.internal","password":"WrongPassword"}
                        """)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.type").isEqualTo("https://errors.internal/gateway/invalid-credentials");
    }

    @Test
    void unknownEmailReturns401NotLeakingExistence() {
        webTestClient.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"nobody@demo.internal","password":"Whatever123"}
                        """)
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void registerThenLoginWithNewAccountSucceeds() {
        webTestClient.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"fresh.user@demo.internal","password":"FreshUser@123","name":"Fresh User"}
                        """)
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.user.role").isEqualTo("EMPLOYEE");

        webTestClient.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"fresh.user@demo.internal","password":"FreshUser@123"}
                        """)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void duplicateRegistrationReturns409() {
        webTestClient.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"duplicate.user@demo.internal","password":"Duplicate@123","name":"Dup User"}
                        """)
                .exchange()
                .expectStatus().isCreated();

        webTestClient.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"duplicate.user@demo.internal","password":"Duplicate@123","name":"Dup User"}
                        """)
                .exchange()
                .expectStatus().isEqualTo(409);
    }

    @Test
    void registerWithShortPasswordFailsValidation() {
        webTestClient.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"short.pw@demo.internal","password":"short","name":"Short Pw"}
                        """)
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void logoutWithValidTokenReturns200() {
        String token = webTestClient.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("""
                        {"email":"employee2@demo.internal","password":"Employee2@123"}
                        """)
                .exchange()
                .expectBody(String.class)
                .returnResult()
                .getResponseBody();

        String accessToken = token.split("\"accessToken\":\"")[1].split("\"")[0];

        webTestClient.post().uri("/api/auth/logout")
                .header("Authorization", "Bearer " + accessToken)
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void logoutWithoutTokenReturns401() {
        webTestClient.post().uri("/api/auth/logout")
                .exchange()
                .expectStatus().isUnauthorized();
    }
}
