package com.reservehub.catalog.web.dto;

import java.util.List;
import java.util.UUID;

public record RoomSummary(
        UUID roomId,
        String name,
        String floor,
        Integer capacity,
        List<String> amenities,
        List<SlotSummary> slots
) {
}
