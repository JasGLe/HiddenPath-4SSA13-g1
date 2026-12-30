package com.hiddenpath.userreputationservice.entity.enums;

import java.util.Arrays;
import java.util.List;

/**
 * Badges of a guide. Unlike trust levels they are independent: a guide can have none, one or all.
 * A badge is earned while its three minimums are met, so it is lost if the rating drops.
 */
public enum GuideBadge {
    TOP_RATED(10, 4.5, 0),
    TEN_EXPERIENCES_COMPLETED(0, 0.0, 10);

    private final long minReviews;
    private final double minAverage;
    private final long minCompletedBookings;

    GuideBadge(long minReviews, double minAverage, long minCompletedBookings) {
        this.minReviews = minReviews;
        this.minAverage = minAverage;
        this.minCompletedBookings = minCompletedBookings;
    }

    public static List<GuideBadge> earned(long totalReviews, double averageRating, long completedBookings) {
        return Arrays.stream(values())
                .filter(b -> totalReviews >= b.minReviews
                        && averageRating >= b.minAverage
                        && completedBookings >= b.minCompletedBookings)
                .toList();
    }
}
