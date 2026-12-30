package com.hiddenpath.userreputationservice.dto;

import java.util.Map;
import java.util.UUID;

public record ReputationResponse(UUID guideId, double averageRating, long totalReviews,
                                 Map<Integer, Long> distribution, DetailedRatings details) {

    /** Average of each detailed rating over the reviews that have it; null when none has it. */
    public record DetailedRatings(Double communication, Double safety, Double authenticity) {}
}