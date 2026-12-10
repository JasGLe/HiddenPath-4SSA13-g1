package com.hiddenpath.booking.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

@FeignClient(name = "experience-service")
public interface ExperienceClient {

    @GetMapping("/api/experiences/{id}")
    ExperienceResponse getExperienceById(@PathVariable("id") UUID id);
}