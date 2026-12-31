package com.hiddenpath.itinerary.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.LocalTime;
import java.util.UUID;

public record AddItineraryItemRequest(
        @NotNull(message = "experienceId est obligatoire")
        UUID experienceId,

        @Min(value = 1, message = "dayNumber doit être supérieur ou égal à 1")
        Integer dayNumber,

        LocalTime startTime,
        LocalTime endTime
) {
}
