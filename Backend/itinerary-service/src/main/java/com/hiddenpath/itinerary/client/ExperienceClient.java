package com.hiddenpath.itinerary.client;

import com.hiddenpath.itinerary.dto.external.ExperienceDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;
import java.util.UUID;

/**
 * Client OpenFeign vers experience-service (résolu via Eureka, sans URL ni port en dur).
 */
@FeignClient(name = "experience-service")
public interface ExperienceClient {

    @GetMapping("/api/experiences")
    List<ExperienceDto> findAll();

    @GetMapping("/api/experiences/{id}")
    ExperienceDto findById(@PathVariable("id") UUID id);
}
