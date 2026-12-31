package com.hiddenpath.experience.dto;

import com.hiddenpath.experience.enums.ExperienceStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record ExperienceResponse(
        UUID id,
        UUID guideId,
        String title,
        String description,
        BigDecimal price,
        int durationMinutes,
        int maxParticipants,
        String city,
        ExperienceStatus status,
        UUID categoryId,
        String categoryName,
        String coverImageUrl,
        List<ExperienceImageResponse> images,
        String rejectionReason,
        Long guideProfileId
) {
    public ExperienceResponse(
            UUID id,
            UUID guideId,
            String title,
            String description,
            BigDecimal price,
            int durationMinutes,
            int maxParticipants,
            String city,
            ExperienceStatus status,
            UUID categoryId
    ) {
        this(id, guideId, title, description, price, durationMinutes,
                maxParticipants, city, status, categoryId, null, null, List.of(), null, null);
    }
}