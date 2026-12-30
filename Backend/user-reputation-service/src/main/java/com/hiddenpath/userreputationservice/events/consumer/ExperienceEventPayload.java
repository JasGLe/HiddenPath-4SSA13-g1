package com.hiddenpath.userreputationservice.events.consumer;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.UUID;

/** Payload of experience.published/unpublished/deleted.v1 (contract: Documentation/events/README.md). */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ExperienceEventPayload(
        UUID experienceId,
        UUID guideId,
        String title,
        String city) {
}
