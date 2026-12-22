package com.reservehub.booking.error;

public class RoomSlotNotFoundException extends RuntimeException {
    public RoomSlotNotFoundException(String message) {
        super(message);
    }
}
