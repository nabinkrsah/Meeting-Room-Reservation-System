package com.reservehub.booking.client;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record CatalogSlotValidation(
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
