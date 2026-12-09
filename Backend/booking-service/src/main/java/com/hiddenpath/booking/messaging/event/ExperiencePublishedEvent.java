package com.hiddenpath.booking.messaging.event;

import java.math.BigDecimal;
import java.util.UUID;

public record ExperiencePublishedEvent(
        String eventId,
        UUID experienceId,
        UUID guideId,
        String title,
        BigDecimal price,
        int maxParticipants,
        int durationMinutes,
        String status
) {
}
