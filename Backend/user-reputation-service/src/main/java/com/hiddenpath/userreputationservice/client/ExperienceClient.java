package com.hiddenpath.userreputationservice.client;

import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.config.FeignConfig;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/**
 * Synchronous client for experience-service, resolved through Eureka by its
 * spring.application.name (no hard-coded host or port).
 */
@FeignClient(name = "experience-service", configuration = FeignConfig.class)
public interface ExperienceClient {

    @GetMapping("/api/experiences/{id}")
    ExperienceDto getById(@PathVariable("id") UUID id);
}
