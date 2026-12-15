package com.hiddenpath.booking.client.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record ExternalExperienceDto(
        UUID id,
        UUID guideId,
        String title,
        String description,
        BigDecimal price,
        int durationMinutes,
        int maxParticipants,
        String city,
        String status,
        UUID categoryId
) {
}
