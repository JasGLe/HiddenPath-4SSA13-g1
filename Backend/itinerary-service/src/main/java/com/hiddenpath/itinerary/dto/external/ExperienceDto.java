package com.hiddenpath.itinerary.dto.external;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * DTO distant représentant la réponse JSON de experience-service (GET /api/experiences/{id}).
 */
public record ExperienceDto(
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
