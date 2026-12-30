package com.hiddenpath.userreputationservice.messaging.event;

import java.util.UUID;

/** Raised when an admin approves or rejects a guide application. */
public record GuideApplicationDecidedEvent(UUID applicationId, UUID userId, boolean approved, String adminNote) {}
