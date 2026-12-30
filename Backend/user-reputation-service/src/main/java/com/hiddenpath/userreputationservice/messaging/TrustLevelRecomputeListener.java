package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.events.DomainEvents;
import com.hiddenpath.userreputationservice.events.EventEnvelope;
import com.hiddenpath.userreputationservice.events.EventEnvelopeReader;
import com.hiddenpath.userreputationservice.events.consumer.ReviewEventPayload;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.service.TrustLevelService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * F5 consumer: recomputes the guide's trust level in the background when a review is
 * created, deleted, hidden or restored (review.*.v1 on hiddenpath.events). A recompute is idempotent by nature, so a duplicate
 * message is harmless. Business rejections (unknown/inactive guide) are
 * acknowledged and ignored. Technical failures (experience-service down…) are rethrown: Spring
 * retries them (spring.rabbitmq.listener.simple.retry.*) then the message goes to the DLQ.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrustLevelRecomputeListener {

    private final TrustLevelService trustLevelService;
    private final EventEnvelopeReader reader;

    @RabbitListener(queues = DomainEvents.REVIEW_EVENTS_QUEUE)
    public void onReviewEvent(Message message) {
        EventEnvelope event = reader.read(message);
        ReviewEventPayload review = reader.payload(event, ReviewEventPayload.class);
        if (review.guideId() == null) {
            throw new AmqpRejectAndDontRequeueException(event.type() + " without guideId");
        }
        log.info("Received {} (event {}) for guide {}", event.routingKey(), event.eventId(), review.guideId());
        try {
            trustLevelService.recompute(review.guideId());
        } catch (ResourceNotFoundException | ConflictException e) {
            log.info("Trust level not recomputed for guide {}: {}", review.guideId(), e.getMessage());
        }
    }
}
