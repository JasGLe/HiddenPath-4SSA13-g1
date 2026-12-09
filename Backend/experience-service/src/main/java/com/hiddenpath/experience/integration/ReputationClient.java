package com.hiddenpath.experience.integration;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

@FeignClient(name = "user-reputation-service")
public interface ReputationClient {

    @GetMapping("/api/users/{userId}/reputation")
    IntegrationDtos.ReputationDto getReputation(@PathVariable("userId") UUID userId);
}