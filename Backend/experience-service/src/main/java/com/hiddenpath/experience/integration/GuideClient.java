package com.hiddenpath.experience.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;
import java.util.Map;

@FeignClient(name = "guide-service")
public interface GuideClient {

    @GetMapping("/api/v1/guides")
    List<IntegrationDtos.GuideDto> listGuides();

    @GetMapping("/api/v1/guides/{id}")
    Map<String, Object> getGuide(@PathVariable("id") Long id);

    @GetMapping("/api/v1/guides/{guideId}/availability/check")
    IntegrationDtos.AvailabilityDto checkAvailability(
            @PathVariable("guideId") Long guideId,
            @RequestParam("requestedStart") String requestedStart,
            @RequestParam("requestedEnd") String requestedEnd);
}