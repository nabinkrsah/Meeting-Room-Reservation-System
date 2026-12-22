package com.reservehub.catalog.web.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record SlotSummary(
        UUID slotId,
        LocalDate slotDate,
        Instant startTimeUtc,
        Instant endTimeUtc
) {
}
