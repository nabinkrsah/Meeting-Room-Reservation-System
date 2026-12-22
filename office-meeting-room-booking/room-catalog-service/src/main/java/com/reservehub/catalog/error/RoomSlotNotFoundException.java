package com.reservehub.catalog.error;

public class RoomSlotNotFoundException extends RuntimeException {
    public RoomSlotNotFoundException(String message) {
        super(message);
    }
}
