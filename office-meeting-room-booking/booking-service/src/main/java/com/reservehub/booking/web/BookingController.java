package com.reservehub.booking.web;

import com.reservehub.booking.domain.Booking;
import com.reservehub.booking.domain.BookingStatus;
import com.reservehub.booking.error.ForbiddenException;
import com.reservehub.booking.error.UnauthorizedException;
import com.reservehub.booking.security.CurrentUserContext;
import com.reservehub.booking.security.RequestPrincipal;
import com.reservehub.booking.service.BookingOutcome;
import com.reservehub.booking.service.BookingQueryService;
import com.reservehub.booking.service.CreateBookingUseCase;
import com.reservehub.booking.web.dto.BookingResponse;
import com.reservehub.booking.web.dto.CreateBookingRequest;
import com.reservehub.booking.web.dto.OccupiedSlotsResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final CreateBookingUseCase createBookingUseCase;
    private final BookingQueryService bookingQueryService;

    public BookingController(CreateBookingUseCase createBookingUseCase, BookingQueryService bookingQueryService) {
        this.createBookingUseCase = createBookingUseCase;
        this.bookingQueryService = bookingQueryService;
    }

    @PostMapping
    public ResponseEntity<BookingResponse> createBooking(
            @Valid @RequestBody CreateBookingRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {

        RequestPrincipal principal = requireAuthenticated();
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }
        if (idempotencyKey.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key must be at most 128 characters");
        }

        BookingOutcome outcome = createBookingUseCase.execute(request, idempotencyKey, principal.email());
        BookingResponse body = BookingResponse.from(outcome.booking());

        if (outcome.replayed()) {
            return ResponseEntity.ok().header("Idempotent-Replayed", "true").body(body);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @GetMapping("/occupied-slots")
    public ResponseEntity<OccupiedSlotsResponse> occupiedSlots(
            @RequestParam("location") String location,
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        requireAuthenticated();
        var occupied = bookingQueryService.occupiedSlots(location, date);
        return ResponseEntity.ok(new OccupiedSlotsResponse(location, date, occupied));
    }

    @GetMapping
    public ResponseEntity<List<BookingResponse>> listBookings(
            @RequestParam(value = "scope", defaultValue = "MINE") String scope,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(value = "status", required = false) String status) {

        RequestPrincipal principal = requireAuthenticated();
        BookingStatus statusFilter = parseStatus(status);

        List<Booking> bookings;
        if ("LOCATION".equalsIgnoreCase(scope)) {
            if (!principal.isAdmin()) {
                throw new ForbiddenException("Only OFFICE_ADMIN may view location-wide bookings");
            }
            if (location == null || location.isBlank() || date == null) {
                throw new IllegalArgumentException("location and date are required for scope=LOCATION");
            }
            bookings = bookingQueryService.listLocation(location, date);
        } else {
            bookings = bookingQueryService.listMine(principal.email(), statusFilter);
        }

        return ResponseEntity.ok(bookings.stream().map(BookingResponse::from).toList());
    }

    @PatchMapping("/{id}/cancel")
    public ResponseEntity<BookingResponse> cancelBooking(@PathVariable UUID id) {
        RequestPrincipal principal = requireAuthenticated();
        Booking cancelled = bookingQueryService.cancel(id, principal.email());
        return ResponseEntity.ok(BookingResponse.from(cancelled));
    }

    private BookingStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return BookingStatus.valueOf(status.toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("status must be CONFIRMED or CANCELLED");
        }
    }

    private RequestPrincipal requireAuthenticated() {
        RequestPrincipal principal = CurrentUserContext.get();
        if (principal == null) {
            throw new UnauthorizedException("Missing trusted identity headers");
        }
        return principal;
    }
}
