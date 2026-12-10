
package com.hiddenpath.booking.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDateTime;

@FeignClient(name = "guide-service")
public interface GuideClient {

    @GetMapping("/api/v1/guides/{guideId}/availability/check")
    AvailabilityCheckResponse checkAvailability(
            @PathVariable("guideId") Long guideId,
            @RequestParam("startDateTime") LocalDateTime startDateTime,
            @RequestParam("endDateTime") LocalDateTime endDateTime
    );
}
