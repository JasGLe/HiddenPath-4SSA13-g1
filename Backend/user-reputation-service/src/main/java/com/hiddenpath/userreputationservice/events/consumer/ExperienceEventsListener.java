package com.hiddenpath.userreputationservice.events.consumer;

import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.events.EventEnvelope;
import com.hiddenpath.userreputationservice.events.EventEnvelopeReader;
import com.hiddenpath.userreputationservice.events.inbox.IdempotentConsumer;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshot;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshotRepository;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.service.TrustLevelService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

import static com.hiddenpath.userreputationservice.events.DomainEvents.*;

/**
 * Consumes experience.* events from experience-service: keeps a local copy of the experiences
 * (title, city, published or not) and, once saved, recomputes the guide's trust level because
 * the number of published experiences is one of its criteria.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ExperienceEventsListener {

    static final String CONSUMER = "user-reputation.experience-snapshots";

    private final EventEnvelopeReader reader;
    private final IdempotentConsumer idempotent;
    private final ExperienceSnapshotRepository snapshots;
    private final TrustLevelService trustLevelService;
    private final TransactionTemplate tx;

    @RabbitListener(queues = EXPERIENCE_EVENTS_QUEUE)
    public void onMessage(Message message) {
        EventEnvelope event = reader.read(message);
        String status = statusFor(event.type());
        ExperienceEventPayload p = reader.payload(event, ExperienceEventPayload.class);
        if (p.experienceId() == null) {
            throw new AmqpRejectAndDontRequeueException(event.type() + " without experienceId");
        }
        log.info("Received {} (event {}) for experience {}", event.routingKey(), event.eventId(), p.experienceId());
        Instant occurredAt = event.occurredAt() != null ? event.occurredAt() : Instant.now();

        Boolean changed = tx.execute(s -> idempotent.firstTime(CONSUMER, event) && apply(p, status, occurredAt));
        if (Boolean.TRUE.equals(changed) && p.guideId() != null) {
            recomputeTrustLevel(p);
        }
    }

    private boolean apply(ExperienceEventPayload p, String status, Instant occurredAt) {
        ExperienceSnapshot snapshot = snapshots.findById(p.experienceId()).orElse(null);
        if (snapshot != null) {
            if (occurredAt.isBefore(snapshot.getLastEventAt())) {
                log.info("Experience {}: {} event older than the last one, ignored", p.experienceId(), status);
                return false;
            }
            if (snapshot.isDeleted()) {
                log.info("Experience {} already deleted, {} ignored", p.experienceId(), status);
                return false;
            }
        } else {
            snapshot = ExperienceSnapshot.builder().experienceId(p.experienceId()).build();
        }
        if (p.guideId() != null) snapshot.setGuideId(p.guideId());
        if (p.title() != null) snapshot.setTitle(p.title());
        if (p.city() != null) snapshot.setCity(p.city());
        snapshot.setStatus(status);
        snapshot.setLastEventAt(occurredAt);
        snapshots.save(snapshot);
        log.info("Experience {} of guide {} is now {} (local snapshot)", p.experienceId(), p.guideId(), status);
        return true;
    }

    /**
     * Separate transaction, after the snapshot is committed. A failure here does not undo the
     * snapshot: the trust level is recomputed again at the guide's next review anyway.
     */
    private void recomputeTrustLevel(ExperienceEventPayload p) {
        try {
            trustLevelService.recompute(p.guideId());
        } catch (ResourceNotFoundException | ConflictException | BadRequestException e) {
            log.info("Trust level not recomputed for guide {}: {}", p.guideId(), e.getMessage());
        } catch (RuntimeException e) {
            log.warn("Trust level of guide {} not recomputed now ({}), next review will do it",
                    p.guideId(), e.getMessage());
        }
    }

    static String statusFor(String type) {
        return switch (type) {
            case EXPERIENCE_PUBLISHED -> ExperienceDto.PUBLISHED;
            case EXPERIENCE_UNPUBLISHED -> ExperienceSnapshot.UNPUBLISHED;
            case EXPERIENCE_DELETED -> ExperienceSnapshot.DELETED;
            default -> throw new AmqpRejectAndDontRequeueException("Unexpected event type on experience queue: " + type);
        };
    }
}
