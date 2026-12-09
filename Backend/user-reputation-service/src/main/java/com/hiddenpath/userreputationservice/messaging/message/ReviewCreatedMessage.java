package com.hiddenpath.userreputationservice.messaging.message;

import java.time.Instant;
import java.util.UUID;

/** AMQP payload on reputation.events / reputation.review.created. */
public record ReviewCreatedMessage(
        UUID eventId,
        String eventType,
        Instant occurredAt,
        String source,
        UUID reviewId,
        UUID experienceId,
        UUID guideId,
        UUID authorId,
        int rating) {

    public static final String TYPE = "review.created";
}
