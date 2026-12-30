package com.hiddenpath.experience.tracing;

import com.hiddenpath.experience.entities.ExperienceStatusHistory;
import com.hiddenpath.experience.entities.ProcessedEvent;
import com.hiddenpath.experience.outbox.OutboxEvent;
import com.hiddenpath.experience.outbox.OutboxRepository;
import com.hiddenpath.experience.repositories.ExperienceStatusHistoryRepository;
import com.hiddenpath.experience.repositories.ProcessedEventRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Rebuilds what happened for one correlationId inside experience-service: status changes, events stored
 * in the outbox, events sent to RabbitMQ, events consumed. The same id is in the logs of
 * notification-service, which continues the chain.
 */
@Service
public class TraceService {

    public static final String STATUS_CHANGED = "STATUS_CHANGED";
    public static final String EVENT_STORED = "EVENT_STORED";
    public static final String EVENT_SENT = "EVENT_SENT";
    public static final String EVENT_NOT_SENT = "EVENT_NOT_SENT";
    public static final String EVENT_CONSUMED = "EVENT_CONSUMED";

    private final ExperienceStatusHistoryRepository history;
    private final OutboxRepository outbox;
    private final ProcessedEventRepository processed;

    public TraceService(ExperienceStatusHistoryRepository history, OutboxRepository outbox,
                        ProcessedEventRepository processed) {
        this.history = history;
        this.outbox = outbox;
        this.processed = processed;
    }

    @Schema(description = "Etape d'une requete suivie par son correlationId")
    public record TraceStep(Instant at, @Schema(example = "EVENT_SENT") String step, String detail, String actor) {
    }

    @Schema(description = "Chaine complete d'une requete dans experience-service")
    public record Trace(UUID correlationId, int stepCount, long durationMs, List<TraceStep> steps) {
    }

    @Transactional(readOnly = true)
    public Trace trace(UUID correlationId) {
        List<TraceStep> steps = new ArrayList<>();
        for (ExperienceStatusHistory h : history.findByCorrelationIdOrderByOccurredAtAsc(correlationId)) {
            steps.add(new TraceStep(h.getOccurredAt(), STATUS_CHANGED, statusDetail(h), h.getActorName()));
        }
        for (OutboxEvent event : outbox.findByCorrelationIdOrderByCreatedAtAsc(correlationId)) {
            addEventSteps(steps, event);
        }
        if (steps.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Aucune trace pour le correlationId " + correlationId + ".");
        }
        steps.sort(Comparator.comparing(TraceStep::at));
        long duration = Duration.between(steps.get(0).at(), steps.get(steps.size() - 1).at()).toMillis();
        return new Trace(correlationId, steps.size(), duration, steps);
    }

    private void addEventSteps(List<TraceStep> steps, OutboxEvent event) {
        String name = event.getRoutingKey() + " (event " + event.getId() + ")";
        steps.add(new TraceStep(event.getCreatedAt(), EVENT_STORED,
                name + " ecrit dans l'outbox, meme transaction que le changement", null));
        if (event.getSentAt() != null) {
            steps.add(new TraceStep(event.getSentAt(), EVENT_SENT,
                    name + " envoye a RabbitMQ apres " + (event.getAttempts() + 1) + " tentative(s)", null));
        } else if (event.getAttempts() > 0) {
            steps.add(new TraceStep(event.getNextAttemptAt(), EVENT_NOT_SENT,
                    name + " en statut " + event.getStatus() + " : " + event.getLastError(), null));
        }
        for (ProcessedEvent consumed : processed.findByIdEndingWith(":" + event.getId())) {
            String queue = consumed.getId().substring(0, consumed.getId().lastIndexOf(':'));
            steps.add(new TraceStep(consumed.getProcessedAt(), EVENT_CONSUMED,
                    event.getRoutingKey() + " traite par la file " + queue, null));
        }
    }

    private static String statusDetail(ExperienceStatusHistory h) {
        String from = h.getFromStatus() == null ? "(creation)" : h.getFromStatus().name();
        String reason = h.getReason() == null ? "" : " : " + h.getReason();
        return "experience " + h.getExperienceId() + " " + from + " -> " + h.getToStatus() + reason;
    }
}
