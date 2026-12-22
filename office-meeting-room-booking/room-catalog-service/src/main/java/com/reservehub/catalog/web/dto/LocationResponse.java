package com.reservehub.catalog.web.dto;

public record LocationResponse(
        String locationCode,
        String locationName,
        String timezone
) {
}
