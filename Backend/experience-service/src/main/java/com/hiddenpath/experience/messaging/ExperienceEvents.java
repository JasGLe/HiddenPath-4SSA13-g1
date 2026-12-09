package com.hiddenpath.experience.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public final class ExperienceEvents {

    private ExperienceEvents() {}

    public record ExperienceSubmittedEvent(UUID experienceId, UUID guideId,
                                           Long guideProfileId, Instant submittedAt) {}

    /** Utilise pour ExperiencePublished et ExperienceUpdated (memes champs). */
    public record ExperiencePublishedEvent(UUID experienceId, UUID guideId, String title,
                                           BigDecimal price, String city, Object categoryId,
                                           int maxParticipants, Instant occurredAt) {}

    public record ExperienceArchivedEvent(UUID experienceId, Instant occurredAt) {}

    public record ExperienceRejectedEvent(UUID experienceId, UUID guideId,
                                          String reason, Instant occurredAt) {}
}