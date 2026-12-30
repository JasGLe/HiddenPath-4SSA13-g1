package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.ReputationPoint;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;

import java.time.Instant;

/** averageRating is null when the guide had no review at that time. */
public record ReputationPointResponse(Instant recordedAt, Double averageRating, long totalReviews, TrustLevel trustLevel) {

    public static ReputationPointResponse from(ReputationPoint p) {
        return new ReputationPointResponse(p.getRecordedAt(), p.getAverageRating(), p.getTotalReviews(), p.getTrustLevel());
    }
}
