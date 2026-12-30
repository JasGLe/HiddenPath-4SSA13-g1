package com.hiddenpath.userreputationservice.messaging.message;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * AMQP payload on hiddenpath.notifications, consumed by notification-service.
 * userId/type/title/message match notification-service's CreateNotificationRequest.
 */
public record NotificationMessage(
        UUID eventId,
        Instant occurredAt,
        String source,
        String userId,
        String type,
        String title,
        String message,
        Map<String, Object> data) {

    public static final String REVIEW_RECEIVED = "REVIEW_RECEIVED";
    public static final String TRUST_LEVEL_CHANGED = "TRUST_LEVEL_CHANGED";
    public static final String ACCOUNT_STATUS_CHANGED = "ACCOUNT_STATUS_CHANGED";
    public static final String GUIDE_APPLICATION_DECIDED = "GUIDE_APPLICATION_DECIDED";
    public static final String APPEAL_DECIDED = "APPEAL_DECIDED";
    public static final String REVIEW_REPLIED = "REVIEW_REPLIED";
    public static final String REVIEW_HIDDEN = "REVIEW_HIDDEN";
    public static final String REVIEW_RESTORED = "REVIEW_RESTORED";
    public static final String REPORT_DECIDED = "REPORT_DECIDED";
    public static final String BADGE_EARNED = "BADGE_EARNED";
}
