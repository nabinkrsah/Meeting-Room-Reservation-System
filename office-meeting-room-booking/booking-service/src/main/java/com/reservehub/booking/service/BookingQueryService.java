package com.reservehub.booking.service;

import com.reservehub.booking.domain.Booking;
import com.reservehub.booking.domain.BookingStatus;
import com.reservehub.booking.error.BookingNotFoundException;
import com.reservehub.booking.error.ForbiddenException;
import com.reservehub.booking.error.PastBookingCancellationException;
import com.reservehub.booking.repository.BookingRepository;
import com.reservehub.booking.web.dto.OccupiedSlotPair;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class BookingQueryService {

    private final BookingRepository bookingRepository;

    public BookingQueryService(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Transactional(readOnly = true)
    public List<Booking> listMine(String organizerEmail, BookingStatus statusFilter) {
        if (statusFilter != null) {
            return bookingRepository.findAllByOrganizerEmailAndStatusOrderBySlotStartUtcDesc(organizerEmail, statusFilter);
        }
        return bookingRepository.findAllByOrganizerEmailOrderBySlotStartUtcDesc(organizerEmail);
    }

    @Transactional(readOnly = true)
    public List<Booking> listLocation(String locationCode, LocalDate date) {
        return bookingRepository.findAllByLocationCodeAndSlotDateOrderBySlotStartUtcAsc(locationCode, date);
    }

    @Transactional(readOnly = true)
    public List<OccupiedSlotPair> occupiedSlots(String locationCode, LocalDate date) {
        return bookingRepository
                .findAllByLocationCodeAndSlotDateAndStatusOrderBySlotStartUtcAsc(locationCode, date, BookingStatus.CONFIRMED)
                .stream()
                .map(b -> new OccupiedSlotPair(b.getRoomId(), b.getSlotId()))
                .toList();
    }

    @Transactional
    public Booking cancel(UUID bookingId, String callerEmail) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException("Unknown booking: " + bookingId));

        if (!booking.getOrganizerEmail().equalsIgnoreCase(callerEmail)) {
            throw new ForbiddenException("You may only cancel your own bookings");
        }

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            return booking;
        }

        if (booking.getSlotEndUtc().isBefore(Instant.now())) {
            throw new PastBookingCancellationException("Cannot cancel a booking whose meeting has already ended");
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancelledAt(Instant.now());
        return bookingRepository.save(booking);
    }
}
