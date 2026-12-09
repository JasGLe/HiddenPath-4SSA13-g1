package com.hiddenpath.experience.messaging;

import java.time.Instant;
import java.util.UUID;

public final class GuideEvents {

    private GuideEvents() {}

    public record GuideSuspendedEvent(UUID guideId, String reason, Instant occurredAt) {}
}