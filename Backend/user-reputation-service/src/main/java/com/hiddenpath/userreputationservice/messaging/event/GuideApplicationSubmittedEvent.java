package com.hiddenpath.userreputationservice.messaging.event;

import java.util.UUID;

/** Raised when a traveler sends a guide application (confirmation email). */
public record GuideApplicationSubmittedEvent(UUID applicationId, UUID userId, String city) {}
