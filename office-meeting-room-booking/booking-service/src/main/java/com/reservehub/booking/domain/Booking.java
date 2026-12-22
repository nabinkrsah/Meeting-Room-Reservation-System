package com.reservehub.booking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "bookings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Booking {

    @Id
    private UUID id;

    @Column(name = "booking_reference", nullable = false, unique = true, length = 24)
    private String bookingReference;

    @Column(name = "idempotency_key", nullable = false, length = 128)
    private String idempotencyKey;

    @JdbcTypeCode(SqlTypes.CHAR)
    @Column(name = "request_hash", nullable = false, length = 64, columnDefinition = "CHAR(64)")
    private String requestHash;

    @Column(name = "room_id", nullable = false)
    private UUID roomId;

    @Column(name = "slot_id", nullable = false)
    private UUID slotId;

    @Column(name = "location_code", nullable = false, length = 32)
    private String locationCode;

    @Column(name = "room_name", nullable = false, length = 100)
    private String roomName;

    @Column(name = "venue_timezone", nullable = false, length = 64)
    private String venueTimezone;

    @Column(name = "slot_date", nullable = false)
    private LocalDate slotDate;

    @Column(name = "slot_start_utc", nullable = false)
    private Instant slotStartUtc;

    @Column(name = "slot_end_utc", nullable = false)
    private Instant slotEndUtc;

    @Column(name = "meeting_title", length = 140)
    private String meetingTitle;

    @Column(name = "organizer_email", nullable = false, length = 255)
    private String organizerEmail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private BookingStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;
}
