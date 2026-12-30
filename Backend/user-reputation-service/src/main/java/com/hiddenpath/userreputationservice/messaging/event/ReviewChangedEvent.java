package com.hiddenpath.userreputationservice.messaging.event;

import com.hiddenpath.userreputationservice.entity.Review;

import java.util.UUID;

/** Spring application event raised when an existing review stops counting for its guide, or counts again (RESTORED). */
public record ReviewChangedEvent(
        Change change,
        UUID reviewId,
        UUID experienceId,
        UUID guideId,
        UUID authorId) {

    public enum Change { DELETED, HIDDEN, RESTORED }

    public static ReviewChangedEvent of(Change change, Review review) {
        return new ReviewChangedEvent(change, review.getId(), review.getExperienceId(), review.getGuideId(),
                review.getAuthor().getId());
    }
}
