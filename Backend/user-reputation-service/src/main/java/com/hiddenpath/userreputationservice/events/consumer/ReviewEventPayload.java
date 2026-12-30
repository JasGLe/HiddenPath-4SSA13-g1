package com.hiddenpath.userreputationservice.events.consumer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Payload of the review.* events, published by user-reputation itself. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewEventPayload(
        UUID reviewId,
        UUID experienceId,
        UUID guideId,
        UUID authorId) {
}
