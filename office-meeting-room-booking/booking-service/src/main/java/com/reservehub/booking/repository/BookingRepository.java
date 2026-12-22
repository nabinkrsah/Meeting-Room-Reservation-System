package com.reservehub.booking.repository;

import com.reservehub.booking.domain.Booking;
import com.reservehub.booking.domain.BookingStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BookingRepository extends JpaRepository<Booking, UUID> {

    Optional<Booking> findByIdempotencyKey(String idempotencyKey);

    List<Booking> findAllByOrganizerEmailOrderBySlotStartUtcDesc(String organizerEmail);

    List<Booking> findAllByOrganizerEmailAndStatusOrderBySlotStartUtcDesc(String organizerEmail, BookingStatus status);

    List<Booking> findAllByLocationCodeAndSlotDateOrderBySlotStartUtcAsc(String locationCode, LocalDate slotDate);

    List<Booking> findAllByLocationCodeAndSlotDateAndStatusOrderBySlotStartUtcAsc(
            String locationCode, LocalDate slotDate, BookingStatus status);

    long countByRoomIdAndSlotIdAndStatus(UUID roomId, UUID slotId, BookingStatus status);
}
