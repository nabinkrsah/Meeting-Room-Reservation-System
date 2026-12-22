package com.reservehub.catalog.web.dto;

import java.time.LocalDate;
import java.util.List;

public record RoomsResponse(
        String locationCode,
        String locationName,
        String venueTimezone,
        LocalDate date,
        List<RoomSummary> rooms
) {
}
