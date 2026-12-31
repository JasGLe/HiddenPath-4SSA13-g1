package com.hiddenpath.experience.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;
import java.util.UUID;

/** The guide is identified by the Keycloak id, the same as Experience.guideId. */
@FeignClient(name = "guide-service")
public interface GuideClient {

    @GetMapping("/api/v1/guides/{id}")
    Map<String, Object> getGuide(@PathVariable("id") UUID id);

    @GetMapping("/api/v1/guides/{guideId}/availability/check")
    IntegrationDtos.AvailabilityDto checkAvailability(
            @PathVariable("guideId") UUID guideId,
            @RequestParam("requestedStart") String requestedStart,
            @RequestParam("requestedEnd") String requestedEnd);
}