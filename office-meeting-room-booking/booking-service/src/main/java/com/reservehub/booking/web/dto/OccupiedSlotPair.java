package com.reservehub.booking.web.dto;

import java.util.UUID;

public record OccupiedSlotPair(
        UUID roomId,
        UUID slotId
) {
}
