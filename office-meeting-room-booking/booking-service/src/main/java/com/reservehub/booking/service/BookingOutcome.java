package com.reservehub.booking.service;

import com.reservehub.booking.domain.Booking;

public record BookingOutcome(Booking booking, boolean replayed) {
}
