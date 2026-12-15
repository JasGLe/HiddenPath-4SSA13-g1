package com.hiddenpath.userreputationservice.messaging.event;

import java.util.UUID;

/** Raised by UserService.create() when a new HiddenPath profile is saved (welcome email). */
public record UserCreatedEvent(UUID userId) {}
