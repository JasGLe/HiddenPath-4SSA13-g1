package com.hiddenpath.userreputationservice.messaging.event;

import java.util.UUID;

/** Raised when the reviewed guide replies to a review (not when they edit their reply). */
public record ReviewRepliedEvent(UUID reviewId, UUID experienceId, UUID authorId, String reply) {}
