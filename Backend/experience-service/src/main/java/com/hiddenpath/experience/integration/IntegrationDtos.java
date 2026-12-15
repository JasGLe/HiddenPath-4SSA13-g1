package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.enums.ExperienceStatus;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

public final class IntegrationDtos {

    private IntegrationDtos() {
    }

    public record AvailabilityDto(boolean available) {
    }

    public record ReputationDto(UUID guideId, double averageRating, long totalReviews,
                                Map<Integer, Long> distribution) {
    }

    public record ExperienceSummary(UUID id, UUID guideId, String title, String city,
                                    ExperienceStatus status) {
    }

    public record GuideReputationView(ExperienceSummary experience, ReputationDto reputation) {
    }

    public record GuideAvailabilityView(ExperienceSummary experience, Long guideProfileId,
                                        LocalDateTime start, LocalDateTime end, boolean available) {
    }

    public record SubmissionResult(UUID experienceId, ExperienceStatus status, String message) {
    }

    public record BookingReadiness(ExperienceSummary experience, boolean guideAvailable,
                                   double averageRating, long totalReviews,
                                   boolean bookable, String reason) {
    }
}