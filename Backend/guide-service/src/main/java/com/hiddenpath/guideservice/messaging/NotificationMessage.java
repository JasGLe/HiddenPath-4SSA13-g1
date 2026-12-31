package com.hiddenpath.guideservice.messaging;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * JSON sent on hiddenpath.notifications. notification-service rejects a message without
 * userId, type, title or message; userId is the Keycloak "sub" of the recipient.
 */
public record NotificationMessage(
        UUID eventId,
        Instant occurredAt,
        String source,
        String userId,
        String type,
        String title,
        String message,
        Map<String, Object> data
) {}
