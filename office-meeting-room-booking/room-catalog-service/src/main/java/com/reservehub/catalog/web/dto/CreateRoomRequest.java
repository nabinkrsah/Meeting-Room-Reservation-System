package com.reservehub.catalog.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.List;

public record CreateRoomRequest(

        @NotBlank
        String locationCode,

        @NotBlank
        @Size(max = 100)
        String name,

        @Size(max = 32)
        String floor,

        @NotNull
        @Positive
        Integer capacity,

        List<String> amenities,

        @NotNull
        LocalDate slotDate,

        @NotEmpty
        @Valid
        List<SlotWindowRequest> slots
) {
}
