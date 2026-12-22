package com.reservehub.catalog.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record SlotValidationResponse(
        UUID roomId,
        UUID slotId,
        String locationCode,
        String roomName,
        String venueTimezone,
        LocalDate slotDate,
        Instant startTimeUtc,
        Instant endTimeUtc,
        boolean roomActive,
        boolean slotActive
) {
}
