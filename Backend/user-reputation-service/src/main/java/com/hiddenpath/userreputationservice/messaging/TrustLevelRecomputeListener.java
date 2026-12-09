package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.messaging.message.ReviewCreatedMessage;
import com.hiddenpath.userreputationservice.service.TrustLevelService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * F5 consumer: recomputes the guide's trust level in the background after each review.
 * Business rejections (unknown/inactive guide, too few reviews) are acknowledged and ignored.
 * Technical failures (experience-service down…) are rethrown: Spring retries them
 * (spring.rabbitmq.listener.simple.retry.*) then the message goes to the dead-letter queue.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrustLevelRecomputeListener {

    private final TrustLevelService trustLevelService;

    @RabbitListener(queues = MessagingNames.TRUST_RECOMPUTE_QUEUE)
    public void onReviewCreated(ReviewCreatedMessage message) {
        log.info("Received {} (event {}) for guide {}", message.eventType(), message.eventId(), message.guideId());
        try {
            trustLevelService.recompute(message.guideId());
        } catch (ResourceNotFoundException | ConflictException | BadRequestException e) {
            log.info("Trust level not recomputed for guide {}: {}", message.guideId(), e.getMessage());
        }
    }
}
