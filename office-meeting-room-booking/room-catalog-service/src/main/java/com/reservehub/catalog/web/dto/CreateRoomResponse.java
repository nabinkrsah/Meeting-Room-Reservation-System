package com.reservehub.catalog.web.dto;

import java.util.List;
import java.util.UUID;

public record CreateRoomResponse(
        UUID roomId,
        String locationCode,
        String name,
        String floor,
        Integer capacity,
        List<String> amenities,
        boolean active,
        List<SlotSummary> slots
) {
}
