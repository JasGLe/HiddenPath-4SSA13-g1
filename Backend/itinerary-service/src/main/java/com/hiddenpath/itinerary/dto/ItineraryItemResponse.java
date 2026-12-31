package com.hiddenpath.itinerary.dto;

import com.hiddenpath.itinerary.dto.external.ExperienceDto;

import java.time.LocalTime;
import java.util.UUID;

public record ItineraryItemResponse(
        UUID id,
        UUID experienceId,
        Integer dayNumber,
        LocalTime startTime,
        LocalTime endTime,
        ExperienceDto experience
) {
}
