package com.hiddenpath.userreputationservice.messaging.event;

import java.util.UUID;

/** Spring application event raised by ReviewService after a review is saved (F5). */
public record ReviewCreatedEvent(
        UUID reviewId,
        UUID experienceId,
        UUID guideId,
        UUID authorId,
        int rating,
        String comment) {}
