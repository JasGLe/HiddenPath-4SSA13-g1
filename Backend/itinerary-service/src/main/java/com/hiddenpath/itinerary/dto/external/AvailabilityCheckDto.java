package com.hiddenpath.itinerary.dto.external;

/**
 * DTO distant représentant la réponse JSON de guide-service
 * (GET /api/v1/guides/{guideId}/availability/check).
 */
public record AvailabilityCheckDto(
        boolean available
) {
}
