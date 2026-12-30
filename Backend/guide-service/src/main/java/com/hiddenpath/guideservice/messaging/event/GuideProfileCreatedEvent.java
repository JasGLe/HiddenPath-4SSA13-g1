package com.hiddenpath.guideservice.messaging.event;

import java.time.Instant;

public record GuideProfileCreatedEvent(
        Long guideId,
        Long userId,
        String profile,
        Instant occurredAt
) {}