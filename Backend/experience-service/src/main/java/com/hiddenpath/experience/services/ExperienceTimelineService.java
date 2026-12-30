package com.hiddenpath.experience.services;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceStatusHistory;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.repositories.ExperienceStatusHistoryRepository;
import com.hiddenpath.experience.security.CurrentUser;
import com.hiddenpath.experience.tracing.Correlation;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Writes and reads the status history. record() joins the transaction of the status change. */
@Service
public class ExperienceTimelineService {

    public static final String SYSTEM_ACTOR = "system";

    private final ExperienceStatusHistoryRepository history;

    public ExperienceTimelineService(ExperienceStatusHistoryRepository history) {
        this.history = history;
    }

    @Schema(description = "Changement de statut d'une experience")
    public record TimelineEntry(ExperienceStatus from, ExperienceStatus to, UUID actorId, String actor,
                                String reason, UUID correlationId, Instant at) {
    }

    /** Call after the status was changed on the entity, inside the same transaction. */
    public void record(Experience e, ExperienceStatus from, String reason, UUID correlationId) {
        if (from == e.getStatus()) {
            return;
        }
        CurrentUser actor = CurrentUser.get();
        ExperienceStatusHistory row = new ExperienceStatusHistory();
        row.setExperienceId(e.getId());
        row.setFromStatus(from);
        row.setToStatus(e.getStatus());
        row.setActorId(actor.id());
        row.setActorName(actor == CurrentUser.ANONYMOUS ? SYSTEM_ACTOR : actor.username());
        row.setReason(reason);
        row.setCorrelationId(Correlation.resolve(correlationId));
        row.setOccurredAt(Instant.now());
        history.save(row);
    }

    public void record(Experience e, ExperienceStatus from, String reason) {
        record(e, from, reason, null);
    }

    @Transactional(readOnly = true)
    public List<TimelineEntry> timeline(UUID experienceId) {
        return history.findByExperienceIdOrderByOccurredAtAsc(experienceId).stream()
                .map(ExperienceTimelineService::toEntry).toList();
    }

    static TimelineEntry toEntry(ExperienceStatusHistory h) {
        return new TimelineEntry(h.getFromStatus(), h.getToStatus(), h.getActorId(), h.getActorName(),
                h.getReason(), h.getCorrelationId(), h.getOccurredAt());
    }
}
