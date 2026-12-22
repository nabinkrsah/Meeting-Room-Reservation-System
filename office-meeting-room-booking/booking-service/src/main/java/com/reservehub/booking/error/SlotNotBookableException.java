package com.reservehub.booking.error;

/** Thrown when a slot exists in the catalog but is inactive, its room is inactive, or it has already ended. */
public class SlotNotBookableException extends RuntimeException {
    public SlotNotBookableException(String message) {
        super(message);
    }
}
