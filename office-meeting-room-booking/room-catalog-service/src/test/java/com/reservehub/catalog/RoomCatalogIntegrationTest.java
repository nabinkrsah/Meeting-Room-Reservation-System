package com.reservehub.catalog;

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

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RoomCatalogIntegrationTest {

    @Container
    static PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("room_catalog_db")
            .withUsername("room_catalog_app")
            .withPassword("room_catalog_dev_password");

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @LocalServerPort
    int port;

    @Autowired
    TestRestTemplate restTemplate;

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private HttpHeaders employeeHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Email", "employee@demo.internal");
        headers.set("X-User-Role", "EMPLOYEE");
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private HttpHeaders adminHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-User-Email", "admin@demo.internal");
        headers.set("X-User-Role", "OFFICE_ADMIN");
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    void listRoomsWithoutIdentityHeadersReturns401() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                url("/api/rooms?location=MTV-40&date=" + LocalDate.now()), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void locationsAreSeededIdempotentlyOnStartup() {
        ResponseEntity<Map[]> response = restTemplate.exchange(
                url("/api/locations"), HttpMethod.GET, new HttpEntity<>(employeeHeaders()), Map[].class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).hasSize(2);
        assertThat(response.getBody())
                .extracting(m -> m.get("locationCode"))
                .containsExactlyInAnyOrder("MTV-40", "NYC-9TH");
    }

    @Test
    void roomsEndpointReturnsSeededRoomsWithUtcSlots() {
        ResponseEntity<Map> response = restTemplate.exchange(
                url("/api/rooms?location=MTV-40&date=" + LocalDate.now()),
                HttpMethod.GET, new HttpEntity<>(employeeHeaders()), Map.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().get("venueTimezone")).isEqualTo("America/Los_Angeles");
        var rooms = (java.util.List<?>) response.getBody().get("rooms");
        assertThat(rooms).hasSize(3);
    }

    @Test
    void employeeCannotCreateRoom() {
        String body = """
                {"locationCode":"MTV-40","name":"Employee Attempt Room","capacity":4,
                 "slotDate":"2026-12-29","slots":[{"localStartTime":"09:00","localEndTime":"10:00"}]}
                """;
        ResponseEntity<String> response = restTemplate.exchange(
                url("/api/rooms"), HttpMethod.POST, new HttpEntity<>(body, employeeHeaders()), String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void adminCreatesRoomThenDuplicateNameConflicts() {
        String body = """
                {"locationCode":"MTV-40","name":"Executive Suite D","capacity":10,
                 "slotDate":"2026-12-29","slots":[{"localStartTime":"09:00","localEndTime":"10:00"}]}
                """;
        ResponseEntity<Map> created = restTemplate.exchange(
                url("/api/rooms"), HttpMethod.POST, new HttpEntity<>(body, adminHeaders()), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(created.getBody().get("roomId")).isNotNull();

        ResponseEntity<String> duplicate = restTemplate.exchange(
                url("/api/rooms"), HttpMethod.POST, new HttpEntity<>(body, adminHeaders()), String.class);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(duplicate.getBody()).contains("duplicate-room-name");
    }

    @Test
    void slotCrossingMidnightUtcStillReturnsUnderItsLocalVenueDate() {
        // 17:30-18:30 America/Los_Angeles on 2026-12-16 is 01:30-02:30 UTC on 2026-12-17 (PST, UTC-8).
        String body = """
                {"locationCode":"MTV-40","name":"Midnight Boundary Room","capacity":4,
                 "slotDate":"2026-12-16","slots":[{"localStartTime":"17:30","localEndTime":"18:30"}]}
                """;
        ResponseEntity<Map> created = restTemplate.exchange(
                url("/api/rooms"), HttpMethod.POST, new HttpEntity<>(body, adminHeaders()), Map.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        var slots = (java.util.List<Map<String, Object>>) created.getBody().get("slots");
        assertThat(slots).hasSize(1);
        assertThat((String) slots.get(0).get("slotDate")).isEqualTo("2026-12-16");
        assertThat((String) slots.get(0).get("startTimeUtc")).startsWith("2026-12-17T01:30");

        ResponseEntity<Map> rooms = restTemplate.exchange(
                url("/api/rooms?location=MTV-40&date=2026-12-16"),
                HttpMethod.GET, new HttpEntity<>(employeeHeaders()), Map.class);
        var roomList = (java.util.List<Map<String, Object>>) rooms.getBody().get("rooms");
        boolean found = roomList.stream()
                .filter(r -> "Midnight Boundary Room".equals(r.get("name")))
                .flatMap(r -> ((java.util.List<Map<String, Object>>) r.get("slots")).stream())
                .anyMatch(s -> "2026-12-16".equals(s.get("slotDate")));
        assertThat(found)
                .as("slot must appear under its local venue date even though start_time_utc is on the next UTC day")
                .isTrue();
    }

    @Test
    void slotValidationEndpointServesBookingServiceContract() {
        ResponseEntity<Map> rooms = restTemplate.exchange(
                url("/api/rooms?location=NYC-9TH&date=" + LocalDate.now()),
                HttpMethod.GET, new HttpEntity<>(employeeHeaders()), Map.class);
        var roomList = (java.util.List<Map<String, Object>>) rooms.getBody().get("rooms");
        var firstRoom = roomList.get(0);
        var slots = (java.util.List<Map<String, Object>>) firstRoom.get("slots");
        String roomId = (String) firstRoom.get("roomId");
        String slotId = (String) slots.get(0).get("slotId");

        ResponseEntity<Map> validation = restTemplate.getForEntity(
                url("/api/rooms/" + roomId + "/slots/" + slotId), Map.class);
        assertThat(validation.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(validation.getBody().get("venueTimezone")).isEqualTo("America/New_York");
        assertThat(validation.getBody().get("roomActive")).isEqualTo(true);
        assertThat(validation.getBody().get("slotActive")).isEqualTo(true);
    }
}
