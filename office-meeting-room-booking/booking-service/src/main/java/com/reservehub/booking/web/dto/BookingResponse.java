package com.reservehub.booking.web.dto;

import com.reservehub.booking.domain.Booking;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record BookingResponse(
        UUID id,
        String bookingReference,
        UUID roomId,
        UUID slotId,
        String locationCode,
        String roomName,
        String venueTimezone,
        LocalDate slotDate,
        Instant slotStartUtc,
        Instant slotEndUtc,
        String meetingTitle,
        String organizerEmail,
        String status,
        Instant createdAt,
        Instant cancelledAt
) {
    public static BookingResponse from(Booking booking) {
        return new BookingResponse(
                booking.getId(),
                booking.getBookingReference(),
                booking.getRoomId(),
                booking.getSlotId(),
                booking.getLocationCode(),
                booking.getRoomName(),
                booking.getVenueTimezone(),
                booking.getSlotDate(),
                booking.getSlotStartUtc(),
                booking.getSlotEndUtc(),
                booking.getMeetingTitle(),
                booking.getOrganizerEmail(),
                booking.getStatus().name(),
                booking.getCreatedAt(),
                booking.getCancelledAt()
        );
    }
}
