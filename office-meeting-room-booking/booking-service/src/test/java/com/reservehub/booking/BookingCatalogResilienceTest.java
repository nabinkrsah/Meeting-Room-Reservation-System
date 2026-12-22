package com.reservehub.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BookingCatalogResilienceTest {

    @Container
    static PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("booking_db")
            .withUsername("booking_app")
            .withPassword("booking_dev_password");

    static WireMockServer wireMockServer;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);

        wireMockServer = new WireMockServer(0);
        wireMockServer.start();
        registry.add("catalog-client.base-url", () -> "http://localhost:" + wireMockServer.port());
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate restTemplate;

    private ResponseEntity<String> postBooking(UUID roomId, UUID slotId) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-User-Email", "resilience-tester@demo.internal");
        headers.set("X-User-Role", "EMPLOYEE");
        headers.set("Idempotency-Key", UUID.randomUUID().toString());
        String body = "{\"roomId\":\"" + roomId + "\",\"slotId\":\"" + slotId + "\"}";
        return restTemplate.exchange("http://localhost:" + port + "/api/bookings",
                HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }

    @Test
    void catalog404YieldsBooking404() {
        wireMockServer.resetAll();
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        wireMockServer.stubFor(get(urlPathMatching("/api/rooms/.*/slots/.*"))
                .willReturn(aResponse().withStatus(404)));

        ResponseEntity<String> response = postBooking(roomId, slotId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).contains("room-slot-not-found");
    }

    @Test
    void inactiveSlotYields400() {
        wireMockServer.resetAll();
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        Instant start = Instant.now().plusSeconds(3600);
        Instant end = start.plusSeconds(3600);
        String body = """
                {"roomId":"%s","slotId":"%s","locationCode":"TEST-LOC","roomName":"Inactive Room",
                 "venueTimezone":"UTC","slotDate":"%s","startTimeUtc":"%s","endTimeUtc":"%s",
                 "roomActive":true,"slotActive":false}
                """.formatted(roomId, slotId, LocalDate.now(), start, end);
        wireMockServer.stubFor(get(urlPathMatching("/api/rooms/.*/slots/.*"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body)));

        ResponseEntity<String> response = postBooking(roomId, slotId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("slot-in-past");
    }

    @Test
    void pastSlotYields400() {
        wireMockServer.resetAll();
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        Instant start = Instant.now().minusSeconds(7200);
        Instant end = Instant.now().minusSeconds(3600);
        String body = """
                {"roomId":"%s","slotId":"%s","locationCode":"TEST-LOC","roomName":"Past Room",
                 "venueTimezone":"UTC","slotDate":"%s","startTimeUtc":"%s","endTimeUtc":"%s",
                 "roomActive":true,"slotActive":true}
                """.formatted(roomId, slotId, LocalDate.now().minusDays(1), start, end);
        wireMockServer.stubFor(get(urlPathMatching("/api/rooms/.*/slots/.*"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(body)));

        ResponseEntity<String> response = postBooking(roomId, slotId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void catalogTimeoutExceeding2SecondsYields503() {
        wireMockServer.resetAll();
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        wireMockServer.stubFor(get(urlPathMatching("/api/rooms/.*/slots/.*"))
                .willReturn(aResponse().withStatus(200).withFixedDelay(2500)
                        .withHeader("Content-Type", "application/json").withBody("{}")));

        ResponseEntity<String> response = postBooking(roomId, slotId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(response.getBody()).contains("catalog-unavailable");
    }

    @Test
    void employeeCannotViewLocationWideSchedule() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Email", "employee@demo.internal");
        headers.set("X-User-Role", "EMPLOYEE");
        ResponseEntity<String> response = restTemplate.exchange(
                "http://localhost:" + port + "/api/bookings?scope=LOCATION&location=TEST-LOC&date=" + LocalDate.now(),
                HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void employeeCannotCancelAnotherEmployeesBooking() throws Exception {
        wireMockServer.resetAll();
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        Instant start = Instant.now().plusSeconds(3600);
        Instant end = start.plusSeconds(3600);
        String catalogBody = """
                {"roomId":"%s","slotId":"%s","locationCode":"TEST-LOC","roomName":"Ownership Room",
                 "venueTimezone":"UTC","slotDate":"%s","startTimeUtc":"%s","endTimeUtc":"%s",
                 "roomActive":true,"slotActive":true}
                """.formatted(roomId, slotId, LocalDate.now(), start, end);
        wireMockServer.stubFor(get(urlPathMatching("/api/rooms/.*/slots/.*"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json").withBody(catalogBody)));

        ResponseEntity<String> created = postBooking(roomId, slotId);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String bookingId = new ObjectMapper().readTree(created.getBody()).get("id").asText();

        HttpHeaders otherUserHeaders = new HttpHeaders();
        otherUserHeaders.set("X-User-Email", "someone-else@demo.internal");
        otherUserHeaders.set("X-User-Role", "EMPLOYEE");
        ResponseEntity<String> cancelAttempt = restTemplate.exchange(
                "http://localhost:" + port + "/api/bookings/" + bookingId + "/cancel",
                HttpMethod.PATCH, new HttpEntity<>(otherUserHeaders), String.class);
        assertThat(cancelAttempt.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
