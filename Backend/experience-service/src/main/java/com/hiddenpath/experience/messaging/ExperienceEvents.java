package com.hiddenpath.experience.messaging;

import java.time.Instant;
import java.util.UUID;

public final class ExperienceEvents {

    private ExperienceEvents() {}

    public record ExperienceSubmittedEvent(UUID experienceId, UUID guideId,
                                           Long guideProfileId, Instant submittedAt) {}

    public record ExperienceStatusChangedEvent(UUID experienceId, UUID guideId,
                                               String status, String reason, Instant occurredAt) {}
}