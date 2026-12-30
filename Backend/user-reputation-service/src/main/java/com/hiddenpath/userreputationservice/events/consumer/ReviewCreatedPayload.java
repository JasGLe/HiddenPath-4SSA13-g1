package com.hiddenpath.userreputationservice.events.consumer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Payload of review.created.v1, published by user-reputation itself. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ReviewCreatedPayload(
        UUID reviewId,
        UUID experienceId,
        UUID guideId,
        UUID authorId,
        int rating) {
}
