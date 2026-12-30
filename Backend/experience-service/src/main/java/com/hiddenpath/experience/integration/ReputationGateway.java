package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.integration.IntegrationDtos.ReputationDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.UUID;

/**
 * Reputation of a guide for the features that must still answer when user-reputation-service is down
 * (graceful degradation): the caller gets "unavailable" instead of a 503.
 */
@Component
public class ReputationGateway {

    private final ReputationClient reputationClient;
    private final ResilientCaller caller;

    public ReputationGateway(ReputationClient reputationClient, ResilientCaller caller) {
        this.reputationClient = reputationClient;
        this.caller = caller;
    }

    /** @param available false when the service did not answer (timeout, 5xx, open circuit) */
    public record GuideReputation(ReputationDto reputation, boolean available) {

        public boolean hasReviews() {
            return available && reputation.totalReviews() > 0;
        }
    }

    public GuideReputation find(UUID guideId) {
        try {
            ReputationDto dto = caller.call(ExperienceIntegrationService.REPUTATION_SERVICE,
                    () -> reputationClient.getReputation(guideId));
            return new GuideReputation(dto, true);
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                // guide without profile yet in user-reputation: a new guide, not a failure
                return new GuideReputation(new ReputationDto(guideId, 0, 0, Map.of()), true);
            }
            return new GuideReputation(null, false);
        }
    }
}
