package com.hiddenpath.userreputationservice.messaging.event;

import java.util.UUID;

/** Raised when an admin accepts or rejects a suspension appeal. */
public record SuspensionAppealDecidedEvent(UUID appealId, UUID userId, boolean accepted, String adminNote) {}
