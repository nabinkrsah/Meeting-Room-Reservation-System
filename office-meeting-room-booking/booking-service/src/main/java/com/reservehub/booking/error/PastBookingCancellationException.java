package com.reservehub.booking.error;

public class PastBookingCancellationException extends RuntimeException {
    public PastBookingCancellationException(String message) {
        super(message);
    }
}
