package com.hiddenpath.userreputationservice.entity.enums;

/**
 * Traveler-side reputation badge, from lowest to highest.
 * Each badge needs a minimum number of completed bookings, a minimum reliability
 * (completed / (completed + cancelled)), a minimum number of distinct cities visited
 * and a minimum review rate (reviews written / completed bookings).
 */
public enum TravelerBadge {
    NEW_TRAVELER(0, 0.0, 0, 0.0),
    EXPLORER(1, 0.0, 1, 0.0),
    GLOBETROTTER(3, 0.8, 3, 0.0),
    TRUSTED_TRAVELER(5, 0.9, 3, 0.5);

    private final long minCompleted;
    private final double minReliability;
    private final int minCities;
    private final double minReviewRate;

    TravelerBadge(long minCompleted, double minReliability, int minCities, double minReviewRate) {
        this.minCompleted = minCompleted;
        this.minReliability = minReliability;
        this.minCities = minCities;
        this.minReviewRate = minReviewRate;
    }

    /** Highest badge whose thresholds are all met; null rates count as 0. */
    public static TravelerBadge compute(long completed, Double reliability, int cities, Double reviewRate) {
        double rel = reliability == null ? 0 : reliability;
        double rev = reviewRate == null ? 0 : reviewRate;
        TravelerBadge[] badges = values();
        for (int i = badges.length - 1; i > 0; i--) {
            TravelerBadge b = badges[i];
            if (completed >= b.minCompleted && rel >= b.minReliability
                    && cities >= b.minCities && rev >= b.minReviewRate) {
                return b;
            }
        }
        return NEW_TRAVELER;
    }
}
