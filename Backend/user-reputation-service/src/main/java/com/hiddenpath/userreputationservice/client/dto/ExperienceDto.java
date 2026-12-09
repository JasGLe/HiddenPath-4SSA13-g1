package com.hiddenpath.userreputationservice.client.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Local copy of experience-service's ExperienceResponse.
 * status is kept as a String so a new status on the provider side does not break decoding.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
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
        UUID categoryId) {

    public static final String PUBLISHED = "PUBLISHED";

    public boolean isPublished() {
        return PUBLISHED.equals(status);
    }
}
