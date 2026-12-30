package com.hiddenpath.userreputationservice.events.projection;

import com.hiddenpath.userreputationservice.client.ExperienceClient;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * An experience: local snapshot first (experience.* events), OpenFeign to experience-service as
 * fallback. Empty = the experience no longer exists (deleted event or 404). Any other remote
 * failure propagates, as before.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExperienceReadModel {

    private final ExperienceSnapshotRepository snapshots;
    private final ExperienceClient experienceClient;

    public Optional<ExperienceDto> find(UUID experienceId) {
        Optional<ExperienceSnapshot> local = snapshots.findById(experienceId);
        if (local.isPresent()) {
            log.debug("Experience {} read from local snapshot ({})", experienceId, local.get().getStatus());
            return local.filter(s -> !s.isDeleted()).map(ExperienceSnapshot::toDto);
        }
        try {
            return Optional.ofNullable(experienceClient.getById(experienceId));
        } catch (FeignException.NotFound e) {
            log.debug("Experience {} no longer exists in experience-service", experienceId);
            return Optional.empty();
        }
    }
}
