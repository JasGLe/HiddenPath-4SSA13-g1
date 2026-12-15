package com.hiddenpath.userreputationservice.events.outbox;

import com.hiddenpath.userreputationservice.events.DomainEvents;
import com.hiddenpath.userreputationservice.events.EventEnvelope;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.security.BearerTokens;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.events.DomainEvents.*;

/**
 * Turns the Spring events already raised by the services into outbox rows.
 * Plain @EventListener = runs synchronously inside the caller's transaction: the row is committed
 * (or rolled back) together with the business change. Payloads carry ids, never emails or names.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DomainEventOutbox {

    private final OutboxEventRepository outbox;
    private final JsonMapper jsonMapper;

    @EventListener
    public void onUserCreated(UserCreatedEvent e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", e.userId());
        add(USER_CREATED, e.userId(), payload);
    }

    @EventListener
    public void onUserStatusChanged(UserStatusChangedEvent e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", e.userId());
        payload.put("previousStatus", e.previousStatus());
        payload.put("newStatus", e.newStatus());
        payload.put("trigger", e.trigger());
        payload.put("confirmedReports", e.confirmedReports());
        add(USER_STATUS_CHANGED, e.userId(), payload);
    }

    @EventListener
    public void onTrustLevelChanged(TrustLevelChangedEvent e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("guideId", e.guideId());
        payload.put("previousLevel", e.previousLevel());
        payload.put("newLevel", e.newLevel());
        payload.put("direction", e.direction());
        payload.put("totalReviews", e.totalReviews());
        payload.put("averageRating", e.averageRating());
        payload.put("publishedExperiences", e.publishedExperiences());
        add(GUIDE_TRUST_LEVEL_CHANGED, e.guideId(), payload);
    }

    @EventListener
    public void onGuideApplicationDecided(GuideApplicationDecidedEvent e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("applicationId", e.applicationId());
        payload.put("userId", e.userId());
        payload.put("approved", e.approved());
        add(GUIDE_APPLICATION_DECIDED, e.userId(), payload);
    }

    @EventListener
    public void onReviewCreated(ReviewCreatedEvent e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reviewId", e.reviewId());
        payload.put("experienceId", e.experienceId());
        payload.put("guideId", e.guideId());
        payload.put("authorId", e.authorId());
        payload.put("rating", e.rating());
        add(REVIEW_CREATED, e.reviewId(), payload);
    }

    private void add(String type, UUID aggregateId, Map<String, Object> payload) {
        Instant now = Instant.now();
        EventEnvelope envelope = new EventEnvelope(UUID.randomUUID(), type, V1, now, SOURCE, aggregateId,
                jsonMapper.valueToTree(payload));
        outbox.save(OutboxEvent.builder()
                .eventId(envelope.eventId())
                .type(type)
                .routingKey(envelope.routingKey())
                .aggregateId(aggregateId)
                .envelope(jsonMapper.writeValueAsString(envelope))
                .createdAt(now)
                // token of the user who caused the event, sent as AMQP header by the relay, then erased
                .authToken(BearerTokens.current().orElse(null))
                .build());
        log.info("Outbox: {} for {} (event {})", envelope.routingKey(), aggregateId, envelope.eventId());
    }
}
