package com.reservehub.booking.web.dto;

import java.time.LocalDate;
import java.util.List;

public record OccupiedSlotsResponse(
        String locationCode,
        LocalDate date,
        List<OccupiedSlotPair> occupiedSlots
) {
}
