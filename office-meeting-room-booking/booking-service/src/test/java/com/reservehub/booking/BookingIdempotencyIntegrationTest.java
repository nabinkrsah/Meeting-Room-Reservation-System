package com.reservehub.booking;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.reservehub.booking.domain.BookingStatus;
import com.reservehub.booking.repository.BookingRepository;
import org.junit.jupiter.api.AfterAll;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BookingIdempotencyIntegrationTest {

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

    @AfterAll
    static void stopWireMock() {
        if (wireMockServer != null) {
            wireMockServer.stop();
        }
    }

    private static String catalogBody(UUID roomId, UUID slotId) {
        Instant start = Instant.now().plusSeconds(3600);
        Instant end = start.plusSeconds(3600);
        return """
                {"roomId":"%s","slotId":"%s","locationCode":"TEST-LOC","roomName":"Idempotency Room",
                 "venueTimezone":"UTC","slotDate":"%s","startTimeUtc":"%s","endTimeUtc":"%s",
                 "roomActive":true,"slotActive":true}
                """.formatted(roomId, slotId, LocalDate.now(), start, end);
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    BookingRepository bookingRepository;

    private void stubFor(UUID roomId, UUID slotId) {
        wireMockServer.resetAll();
        wireMockServer.stubFor(get(urlPathMatching("/api/rooms/.*/slots/.*"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody(catalogBody(roomId, slotId))));
    }

    private ResponseEntity<String> postBooking(UUID roomId, UUID slotId, String idempotencyKey, String title) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-User-Email", "idempotency-tester@demo.internal");
        headers.set("X-User-Role", "EMPLOYEE");
        headers.set("Idempotency-Key", idempotencyKey);
        String titleJson = title == null ? "" : ",\"meetingTitle\":\"" + title + "\"";
        String body = "{\"roomId\":\"" + roomId + "\",\"slotId\":\"" + slotId + "\"" + titleJson + "}";
        return restTemplate.exchange("http://localhost:" + port + "/api/bookings",
                HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }

    @Test
    void sequentialReplayWithSamePayloadReturnsOriginalBookingAndSingleRow() throws Exception {
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        stubFor(roomId, slotId);
        String key = UUID.randomUUID().toString();

        ResponseEntity<String> first = postBooking(roomId, slotId, key, "Sequential Replay Test");
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> replay = postBooking(roomId, slotId, key, "Sequential Replay Test");
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(replay.getHeaders().getFirst("Idempotent-Replayed")).isEqualTo("true");

        // Compare the identifying field rather than raw JSON: a DB round-trip truncates Instant
        // precision from nanoseconds to Postgres's microsecond TIMESTAMPTZ resolution, which is a
        // harmless formatting difference, not a semantic one.
        String firstReference = new com.fasterxml.jackson.databind.ObjectMapper().readTree(first.getBody()).get("bookingReference").asText();
        String replayReference = new com.fasterxml.jackson.databind.ObjectMapper().readTree(replay.getBody()).get("bookingReference").asText();
        assertThat(replayReference).isEqualTo(firstReference);

        long rows = bookingRepository.countByRoomIdAndSlotIdAndStatus(roomId, slotId, BookingStatus.CONFIRMED);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void sameKeyWithDifferentPayloadReturns422() {
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        stubFor(roomId, slotId);
        String key = UUID.randomUUID().toString();

        ResponseEntity<String> first = postBooking(roomId, slotId, key, "Original Title");
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        ResponseEntity<String> mismatched = postBooking(roomId, slotId, key, "Different Title");
        assertThat(mismatched.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
        assertThat(mismatched.getBody()).contains("idempotency-key-payload-mismatch");
    }

    @Test
    void fiveConcurrentRequestsWithSameKeyAndPayloadYieldExactlyOneRow() throws InterruptedException {
        UUID roomId = UUID.randomUUID();
        UUID slotId = UUID.randomUUID();
        stubFor(roomId, slotId);
        String key = UUID.randomUUID().toString();
        int threadCount = 5;

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successOrReplay = new AtomicInteger();
        AtomicInteger unexpected = new AtomicInteger();

        for (int i = 0; i < threadCount; i++) {
            executor.submit(() -> {
                try {
                    readyLatch.countDown();
                    startLatch.await();
                    ResponseEntity<String> response = postBooking(roomId, slotId, key, "Race Replay");
                    if (response.getStatusCode() == HttpStatus.CREATED || response.getStatusCode() == HttpStatus.OK) {
                        successOrReplay.incrementAndGet();
                    } else {
                        unexpected.incrementAndGet();
                    }
                } catch (Exception e) {
                    unexpected.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        assertThat(doneLatch.await(30, TimeUnit.SECONDS)).isTrue();
        executor.shutdown();

        assertThat(unexpected.get()).isEqualTo(0);
        assertThat(successOrReplay.get()).isEqualTo(threadCount);

        long rows = bookingRepository.countByRoomIdAndSlotIdAndStatus(roomId, slotId, BookingStatus.CONFIRMED);
        assertThat(rows).isEqualTo(1);
    }
}
