package com.reservehub.booking.service;

import com.reservehub.booking.domain.Booking;
import com.reservehub.booking.repository.BookingRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Isolated so only this write path is wrapped in a database transaction. Keeping the outer
 * orchestrator (CreateBookingUseCase) free of @Transactional ensures the synchronous RestClient
 * call to room-catalog-service never holds a HikariCP connection open.
 */
@Component
public class BookingPersistenceAdapter {

    private final BookingRepository bookingRepository;

    public BookingPersistenceAdapter(BookingRepository bookingRepository) {
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public Booking insertConfirmed(Booking booking) {
        return bookingRepository.saveAndFlush(booking);
    }
}
