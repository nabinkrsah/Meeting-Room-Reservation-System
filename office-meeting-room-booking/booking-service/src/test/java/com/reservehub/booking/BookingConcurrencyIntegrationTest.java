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
import java.util.ArrayList;
import java.util.List;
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

/**
 * The PRD/TRD release gate: 20 threads racing the same room+slot must yield exactly one
 * 201 Created, nineteen 409 Conflicts, and zero 500s, with exactly one CONFIRMED row in
 * booking_db. Verified against a real Testcontainers PostgreSQL 16 instance (not H2), with
 * room-catalog-service stubbed via WireMock so the test is isolated to booking-service.
 */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BookingConcurrencyIntegrationTest {

    private static final UUID ROOM_ID = UUID.randomUUID();
    private static final UUID SLOT_ID = UUID.randomUUID();
    private static final int THREAD_COUNT = 20;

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

        Instant start = Instant.now().plusSeconds(3600);
        Instant end = start.plusSeconds(3600);
        String body = """
                {
                  "roomId": "%s",
                  "slotId": "%s",
                  "locationCode": "TEST-LOC",
                  "roomName": "Concurrency Test Room",
                  "venueTimezone": "UTC",
                  "slotDate": "%s",
                  "startTimeUtc": "%s",
                  "endTimeUtc": "%s",
                  "roomActive": true,
                  "slotActive": true
                }
                """.formatted(ROOM_ID, SLOT_ID, LocalDate.now(), start, end);

        wireMockServer.stubFor(get(urlPathMatching("/api/rooms/.*/slots/.*"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody(body)));
    }

    @AfterAll
    static void stopWireMock() {
        if (wireMockServer != null) {
            wireMockServer.stop();
        }
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate restTemplate;

    @Autowired
    BookingRepository bookingRepository;

    @Test
    void twentyConcurrentBookingsForSameSlotYieldExactlyOneWinner() throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(THREAD_COUNT);
        CountDownLatch readyLatch = new CountDownLatch(THREAD_COUNT);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(THREAD_COUNT);

        AtomicInteger created = new AtomicInteger();
        AtomicInteger conflicts = new AtomicInteger();
        AtomicInteger serverErrors = new AtomicInteger();
        AtomicInteger other = new AtomicInteger();
        List<String> bookingReferences = new ArrayList<>();

        for (int i = 0; i < THREAD_COUNT; i++) {
            final int employeeIndex = i;
            executor.submit(() -> {
                try {
                    readyLatch.countDown();
                    startLatch.await();

                    HttpHeaders headers = new HttpHeaders();
                    headers.setContentType(MediaType.APPLICATION_JSON);
                    headers.set("X-User-Email", "race-employee-" + employeeIndex + "@demo.internal");
                    headers.set("X-User-Role", "EMPLOYEE");
                    headers.set("Idempotency-Key", UUID.randomUUID().toString());

                    String body = "{\"roomId\":\"" + ROOM_ID + "\",\"slotId\":\"" + SLOT_ID + "\"}";

                    ResponseEntity<String> response = restTemplate.exchange(
                            "http://localhost:" + port + "/api/bookings",
                            HttpMethod.POST, new HttpEntity<>(body, headers), String.class);

                    HttpStatus status = (HttpStatus) response.getStatusCode();
                    if (status == HttpStatus.CREATED) {
                        created.incrementAndGet();
                        synchronized (bookingReferences) {
                            bookingReferences.add(response.getBody());
                        }
                    } else if (status == HttpStatus.CONFLICT) {
                        conflicts.incrementAndGet();
                    } else if (status.is5xxServerError()) {
                        serverErrors.incrementAndGet();
                    } else {
                        other.incrementAndGet();
                    }
                } catch (Exception e) {
                    serverErrors.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        boolean finished = doneLatch.await(30, TimeUnit.SECONDS);
        executor.shutdown();

        assertThat(finished).isTrue();
        assertThat(created.get()).as("HTTP 201 Created count").isEqualTo(1);
        assertThat(conflicts.get()).as("HTTP 409 Conflict count").isEqualTo(19);
        assertThat(serverErrors.get()).as("HTTP 500 count").isEqualTo(0);
        assertThat(other.get()).as("unexpected status count").isEqualTo(0);

        long confirmedRows = bookingRepository.countByRoomIdAndSlotIdAndStatus(ROOM_ID, SLOT_ID, BookingStatus.CONFIRMED);
        assertThat(confirmedRows).as("confirmed rows for this room+slot").isEqualTo(1);

        // Cancelling the winner must release the slot for a follow-up booking.
        var winner = bookingRepository.findAllByLocationCodeAndSlotDateOrderBySlotStartUtcAsc("TEST-LOC", LocalDate.now())
                .stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .findFirst()
                .orElseThrow();

        HttpHeaders ownerHeaders = new HttpHeaders();
        ownerHeaders.set("X-User-Email", winner.getOrganizerEmail());
        ownerHeaders.set("X-User-Role", "EMPLOYEE");
        ResponseEntity<String> cancelResponse = restTemplate.exchange(
                "http://localhost:" + port + "/api/bookings/" + winner.getId() + "/cancel",
                HttpMethod.PATCH, new HttpEntity<>(ownerHeaders), String.class);
        assertThat(cancelResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

        HttpHeaders followUpHeaders = new HttpHeaders();
        followUpHeaders.setContentType(MediaType.APPLICATION_JSON);
        followUpHeaders.set("X-User-Email", "follow-up@demo.internal");
        followUpHeaders.set("X-User-Role", "EMPLOYEE");
        followUpHeaders.set("Idempotency-Key", UUID.randomUUID().toString());
        String followUpBody = "{\"roomId\":\"" + ROOM_ID + "\",\"slotId\":\"" + SLOT_ID + "\"}";
        ResponseEntity<String> followUpResponse = restTemplate.exchange(
                "http://localhost:" + port + "/api/bookings",
                HttpMethod.POST, new HttpEntity<>(followUpBody, followUpHeaders), String.class);
        assertThat(followUpResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }
}
