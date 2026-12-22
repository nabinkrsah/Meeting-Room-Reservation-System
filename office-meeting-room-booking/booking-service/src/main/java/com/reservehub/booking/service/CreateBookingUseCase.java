package com.reservehub.booking.service;

import com.reservehub.booking.client.CatalogClient;
import com.reservehub.booking.client.CatalogSlotValidation;
import com.reservehub.booking.domain.Booking;
import com.reservehub.booking.domain.BookingStatus;
import com.reservehub.booking.error.IdempotencyPayloadMismatchException;
import com.reservehub.booking.error.SlotAlreadyBookedException;
import com.reservehub.booking.repository.BookingRepository;
import com.reservehub.booking.util.BookingReferenceGenerator;
import com.reservehub.booking.util.ConstraintViolationInspector;
import com.reservehub.booking.util.RequestHashUtil;
import com.reservehub.booking.web.dto.CreateBookingRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Implements the six-step atomic booking write protocol from the TRD: fast-path idempotency
 * lookup, synchronous catalog validation outside any DB transaction, a short write transaction
 * guarded by PostgreSQL's partial unique index, and SQLSTATE 23505 discrimination.
 */
@Service
public class CreateBookingUseCase {

    private static final Logger log = LoggerFactory.getLogger(CreateBookingUseCase.class);

    private final BookingRepository bookingRepository;
    private final CatalogClient catalogClient;
    private final BookingPersistenceAdapter persistenceAdapter;

    public CreateBookingUseCase(BookingRepository bookingRepository,
                                 CatalogClient catalogClient,
                                 BookingPersistenceAdapter persistenceAdapter) {
        this.bookingRepository = bookingRepository;
        this.catalogClient = catalogClient;
        this.persistenceAdapter = persistenceAdapter;
    }

    public BookingOutcome execute(CreateBookingRequest request, String idempotencyKey, String organizerEmail) {
        String normalizedTitle = request.meetingTitle() == null ? null : request.meetingTitle().trim();
        String requestHash = RequestHashUtil.canonicalHash(
                request.roomId(), request.slotId(), organizerEmail, normalizedTitle);

        Optional<Booking> existing = bookingRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return resolveReplay(existing.get(), requestHash);
        }

        CatalogSlotValidation validation = catalogClient.validateSlot(request.roomId(), request.slotId());

        Booking candidate = Booking.builder()
                .id(UUID.randomUUID())
                .bookingReference(BookingReferenceGenerator.generate())
                .idempotencyKey(idempotencyKey)
                .requestHash(requestHash)
                .roomId(validation.roomId())
                .slotId(validation.slotId())
                .locationCode(validation.locationCode())
                .roomName(validation.roomName())
                .venueTimezone(validation.venueTimezone())
                .slotDate(validation.slotDate())
                .slotStartUtc(validation.startTimeUtc())
                .slotEndUtc(validation.endTimeUtc())
                .meetingTitle(normalizedTitle)
                .organizerEmail(organizerEmail)
                .status(BookingStatus.CONFIRMED)
                .createdAt(Instant.now())
                .build();

        try {
            Booking saved = persistenceAdapter.insertConfirmed(candidate);
            return new BookingOutcome(saved, false);
        } catch (DataIntegrityViolationException ex) {
            return handleConstraintViolation(ex, idempotencyKey, requestHash);
        }
    }

    private BookingOutcome handleConstraintViolation(DataIntegrityViolationException ex, String idempotencyKey, String requestHash) {
        // Concurrent requests sharing this exact idempotency key (duplicate click or retry) can trip
        // either uq_bookings_active_room_slot or uq_bookings_idempotency_key depending on PostgreSQL's
        // internal index-check order, so re-read by idempotency key first regardless of which
        // constraint fired: if the winning row carries the same key, this is a replay, not a conflict.
        Optional<Booking> raced = bookingRepository.findByIdempotencyKey(idempotencyKey);
        if (raced.isPresent()) {
            log.info("Concurrent idempotency-key race detected for key {}, re-reading", idempotencyKey);
            return resolveReplay(raced.get(), requestHash);
        }

        Optional<String> constraint = ConstraintViolationInspector.extractUniqueConstraint(ex);
        if (constraint.isPresent() && constraint.get().equals("uq_bookings_active_room_slot")) {
            throw new SlotAlreadyBookedException("This time slot was booked by another employee.");
        }

        throw ex;
    }

    private BookingOutcome resolveReplay(Booking existing, String requestHash) {
        if (existing.getRequestHash().equals(requestHash)) {
            return new BookingOutcome(existing, true);
        }
        throw new IdempotencyPayloadMismatchException(
                "Idempotency-Key was reused with a different roomId, slotId, or meetingTitle.");
    }
}
