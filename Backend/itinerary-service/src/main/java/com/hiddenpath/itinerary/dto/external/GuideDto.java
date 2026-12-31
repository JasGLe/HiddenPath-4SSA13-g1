package com.hiddenpath.itinerary.dto.external;

/**
 * DTO distant représentant la réponse JSON de guide-service (GET /api/v1/guides/{id}).
 * Note : guide-service utilise Long pour ses identifiants, tandis que experience-service utilise UUID.
 */
public record GuideDto(
        Long id,
        Long userId,
        String profil
) {
}
