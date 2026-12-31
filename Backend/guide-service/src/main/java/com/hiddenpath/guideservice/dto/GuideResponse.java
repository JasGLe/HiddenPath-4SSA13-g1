package com.hiddenpath.guideservice.dto;

/**
 * @param id      number of the calendar, still used by experience-service (guideProfileId)
 * @param guideId Keycloak id of the guide, as in experience-service and booking-service
 */
public record GuideResponse(Long id, String guideId) {}
