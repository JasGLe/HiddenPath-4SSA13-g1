package com.hiddenpath.experience.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.outbox.OutboxEvent;
import com.hiddenpath.experience.outbox.OutboxRepository;
import com.hiddenpath.experience.security.CurrentUser;
import com.hiddenpath.experience.validation.ValidationReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Publishes experience.*.v1 events on the topic exchange hiddenpath.events (EventEnvelope).
 * <p>
 * Every event carries a correlationId (X-Correlation-Id header of the HTTP request, or the
 * triggering eventId, or a new UUID) and the identity of the user who triggered it
 * (payload.actorId = JWT "sub", payload.actorUsername). The JWT itself is NEVER put in a
 * message: a message is persisted by RabbitMQ, can sit in a DLQ for days and is readable by any
 * consumer/admin of the broker; a bearer token found there could be replayed against every API
 * until it expires, and it would be expired anyway when a delayed message is processed.
 * Consumers trust the broker (internal network), not a token.
 * <p>
 * Transactional outbox: events are NOT sent here. They are written to the outbox_events table in the
 * transaction of the caller and sent by {@link com.hiddenpath.experience.outbox.OutboxRelay}: no event is
 * lost when RabbitMQ is down, and no event exists for a change that was rolled back.
 */
@Component
public class ExperienceEventPublisher {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";
    public static final String CAUSE_GUIDE_SUSPENDED = "GUIDE_SUSPENDED";
    private static final Logger log = LoggerFactory.getLogger(ExperienceEventPublisher.class);

    private final OutboxRepository outbox;
    private final ObjectMapper objectMapper;

    public ExperienceEventPublisher(OutboxRepository outbox, ObjectMapper objectMapper) {
        this.outbox = outbox;
        this.objectMapper = objectMapper;
    }

    public void publishSubmitted(Experience e, Long guideProfileId) {
        Map<String, Object> payload = experiencePayload(e);
        payload.put("guideProfileId", guideProfileId);
        send(RabbitConfig.RK_SUBMITTED, RabbitConfig.TYPE_SUBMITTED, e.getId(), null, payload);
    }

    public void publishPublished(Experience e) {
        publishPublished(e, null);
    }

    public void publishPublished(Experience e, UUID correlationId) {
        send(RabbitConfig.RK_PUBLISHED, RabbitConfig.TYPE_PUBLISHED, e.getId(), correlationId, experiencePayload(e));
    }

    public void publishUpdated(Experience e) {
        send(RabbitConfig.RK_UPDATED, RabbitConfig.TYPE_UPDATED, e.getId(), null, experiencePayload(e));
    }

    public void publishUnpublished(Experience e) {
        publishUnpublished(e, null, null);
    }

    /** cause = GUIDE_SUSPENDED when followed by an experience.archived event (notification skips it). */
    public void publishUnpublished(Experience e, String cause, UUID correlationId) {
        Map<String, Object> payload = experiencePayload(e);
        if (cause != null) {
            payload.put("cause", cause);
        }
        send(RabbitConfig.RK_UNPUBLISHED, RabbitConfig.TYPE_UNPUBLISHED, e.getId(), correlationId, payload);
    }

    public void publishArchived(Experience e, String reason, UUID correlationId) {
        Map<String, Object> payload = experiencePayload(e);
        payload.put("reason", reason);
        send(RabbitConfig.RK_ARCHIVED, RabbitConfig.TYPE_ARCHIVED, e.getId(), correlationId, payload);
    }

    public void publishDeleted(Experience e) {
        send(RabbitConfig.RK_DELETED, RabbitConfig.TYPE_DELETED, e.getId(), null, experiencePayload(e));
    }

    public void publishRejected(Experience e, String reason) {
        publishRejected(e, reason, null);
    }

    public void publishRejected(Experience e, String reason, UUID correlationId) {
        Map<String, Object> payload = experiencePayload(e);
        payload.put("reason", reason);
        send(RabbitConfig.RK_REJECTED, RabbitConfig.TYPE_REJECTED, e.getId(), correlationId, payload);
    }

    public void publishStatusChanged(Experience e, String reason, UUID correlationId) {
        if (e.getStatus() == ExperienceStatus.PUBLISHED) {
            publishPublished(e, correlationId);
        } else {
            publishRejected(e, reason, correlationId);
        }
    }

    /**
     * Same as above, with the explainable report of the rules engine: experience.rejected.v1 then carries
     * payload.violations (rule, severity, field, message, suggestion), blockingCount and warningCount.
     * Additive fields only: existing consumers keep reading payload.reason.
     */
    public void publishStatusChanged(Experience e, String reason, UUID correlationId, ValidationReport report) {
        if (e.getStatus() == ExperienceStatus.PUBLISHED) {
            publishPublished(e, correlationId);
            return;
        }
        Map<String, Object> payload = experiencePayload(e);
        payload.put("reason", reason);
        payload.put("violations", objectMapper.convertValue(report.violations(), List.class));
        payload.put("blockingCount", report.blockingCount());
        payload.put("warningCount", report.warningCount());
        send(RabbitConfig.RK_REJECTED, RabbitConfig.TYPE_REJECTED, e.getId(), correlationId, payload);
    }

    private Map<String, Object> experiencePayload(Experience e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("experienceId", e.getId());
        payload.put("guideId", e.getGuideId());
        payload.put("title", e.getTitle());
        payload.put("city", e.getCity());
        payload.put("status", e.getStatus() == null ? null : e.getStatus().name());
        CurrentUser actor = CurrentUser.get();
        payload.put("actorId", actor.id());
        payload.put("actorUsername", actor == CurrentUser.ANONYMOUS ? "system" : actor.username());
        return payload;
    }

    static UUID resolveCorrelationId(UUID explicit) {
        if (explicit != null) {
            return explicit;
        }
        String value = null;
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            value = attrs.getRequest().getHeader(CORRELATION_HEADER);
        }
        if (value == null) {
            value = MDC.get("correlationId");
        }
        if (value != null) {
            try {
                return UUID.fromString(value.trim());
            } catch (IllegalArgumentException ignored) {
                return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));
            }
        }
        return UUID.randomUUID();
    }

    private void send(String routingKey, String type, UUID aggregateId, UUID correlationId,
                      Map<String, Object> payload) {
        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(), type, RabbitConfig.V1, Instant.now(),
                RabbitConfig.SOURCE, aggregateId, resolveCorrelationId(correlationId), payload);
        OutboxEvent row = new OutboxEvent();
        row.setId(envelope.eventId());
        row.setRoutingKey(routingKey);
        row.setType(type);
        row.setAggregateId(aggregateId);
        row.setCorrelationId(envelope.correlationId());
        row.setPayload(serialize(envelope));
        row.setCreatedAt(envelope.occurredAt());
        row.setNextAttemptAt(envelope.occurredAt());
        // same transaction as the business change: committed together or not at all
        outbox.save(row);
        log.info("Outbox <- {} for {} (event {}, correlation {})", routingKey, aggregateId,
                envelope.eventId(), envelope.correlationId());
    }

    private String serialize(EventEnvelope envelope) {
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException ex) {
            // fails the business transaction: better no change than a change without its event
            throw new IllegalStateException("Evenement " + envelope.type() + " non serialisable", ex);
        }
    }
}
