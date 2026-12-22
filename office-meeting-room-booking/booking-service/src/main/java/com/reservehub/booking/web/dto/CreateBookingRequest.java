package com.reservehub.booking.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateBookingRequest(

        @NotNull
        UUID roomId,

        @NotNull
        UUID slotId,

        @Size(max = 140, message = "meetingTitle must be at most 140 characters")
        String meetingTitle
) {
}
