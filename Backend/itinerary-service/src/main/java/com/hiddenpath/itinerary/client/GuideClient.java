package com.hiddenpath.itinerary.client;

import com.hiddenpath.itinerary.dto.external.AvailabilityCheckDto;
import com.hiddenpath.itinerary.dto.external.GuideDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;

/**
 * Client OpenFeign vers guide-service (résolu via Eureka, sans URL ni port en dur).
 * Note d'intégration : guide-service expose des identifiants de type Long.
 * À harmoniser avec experience-service (qui expose guideId en UUID) pour chaîner les deux appels automatiquement.
 */
@FeignClient(name = "guide-service")
public interface GuideClient {

    @GetMapping("/api/v1/guides/{id}")
    GuideDto findById(@PathVariable("id") Long id);

    @GetMapping("/api/v1/guides/{guideId}/availability/check")
    AvailabilityCheckDto checkAvailability(
            @PathVariable("guideId") Long guideId,
            @RequestParam("requestedStart")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime requestedStart,
            @RequestParam("requestedEnd")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            LocalDateTime requestedEnd
    );
}
