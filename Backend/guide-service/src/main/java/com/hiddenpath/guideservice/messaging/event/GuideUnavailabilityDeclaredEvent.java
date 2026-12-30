package com.hiddenpath.guideservice.messaging.event;

import java.time.Instant;
import java.time.LocalDateTime;

public record GuideUnavailabilityDeclaredEvent(
        Long guideId,
        Long periodId,
        LocalDateTime startDateTime,
        LocalDateTime endDateTime,
        Instant occurredAt
) {}