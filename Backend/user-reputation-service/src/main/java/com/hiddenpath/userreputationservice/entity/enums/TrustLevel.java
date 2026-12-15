package com.hiddenpath.userreputationservice.entity.enums;

/**
 * Guide trust levels, from lowest to highest.
 * Each level needs a minimum number of reviews, a minimum average rating and a
 * minimum number of reviewed experiences that are still PUBLISHED in experience-service.
 */
public enum TrustLevel {
    NEWCOMER(0, 0.0, 0),
    BRONZE(3, 3.0, 0),
    SILVER(10, 3.5, 1),
    GOLD(25, 4.0, 2),
    PLATINUM(50, 4.5, 3);

    private final long minReviews;
    private final double minAverage;
    private final long minPublishedExperiences;

    TrustLevel(long minReviews, double minAverage, long minPublishedExperiences) {
        this.minReviews = minReviews;
        this.minAverage = minAverage;
        this.minPublishedExperiences = minPublishedExperiences;
    }

    /** Highest level whose three thresholds are all met; NEWCOMER if none is. */
    public static TrustLevel compute(long totalReviews, double averageRating, long publishedExperiences) {
        TrustLevel[] levels = values();
        for (int i = levels.length - 1; i > 0; i--) {
            TrustLevel l = levels[i];
            if (totalReviews >= l.minReviews
                    && averageRating >= l.minAverage
                    && publishedExperiences >= l.minPublishedExperiences) {
                return l;
            }
        }
        return NEWCOMER;
    }
}
