package com.hiddenpath.guideservice.messaging.event;

import com.hiddenpath.guideservice.enums.SlotStatus;
import java.time.Instant;
import java.time.LocalDateTime;

public record GuideAvailabilityUpdatedEvent(
        Long guideId,
        String keycloakId,
        Long slotId,
        LocalDateTime startDateTime,
        LocalDateTime endDateTime,
        SlotStatus status,
        Instant occurredAt
) {}