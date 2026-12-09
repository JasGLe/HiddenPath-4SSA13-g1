package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ExperienceEvents.ExperienceArchivedEvent;
import com.hiddenpath.experience.messaging.ExperienceEvents.ExperiencePublishedEvent;
import com.hiddenpath.experience.messaging.ExperienceEvents.ExperienceRejectedEvent;
import com.hiddenpath.experience.messaging.ExperienceEvents.ExperienceSubmittedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
public class ExperienceEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ExperienceEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public ExperienceEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishSubmitted(Experience e, Long guideProfileId) {
        send(RabbitConfig.RK_SUBMITTED,
                new ExperienceSubmittedEvent(e.getId(), e.getGuideId(), guideProfileId, Instant.now()));
    }

    public void publishStatusChanged(Experience e, String reason) {
        if (e.getStatus() == ExperienceStatus.PUBLISHED) {
            publishPublished(e);
        } else {
            publishRejected(e, reason);
        }
    }

    public void publishPublished(Experience e) {
        send(RabbitConfig.RK_PUBLISHED, snapshot(e));
    }

    public void publishUpdated(Experience e) {
        send(RabbitConfig.RK_UPDATED, snapshot(e));
    }

    public void publishRejected(Experience e, String reason) {
        send(RabbitConfig.RK_REJECTED,
                new ExperienceRejectedEvent(e.getId(), e.getGuideId(), reason, Instant.now()));
    }

    public void publishArchived(Experience e) {
        send(RabbitConfig.RK_ARCHIVED, new ExperienceArchivedEvent(e.getId(), Instant.now()));
    }

    private ExperiencePublishedEvent snapshot(Experience e) {
        return new ExperiencePublishedEvent(e.getId(), e.getGuideId(), e.getTitle(), e.getPrice(),
                e.getCity(), e.getCategory().getId(), e.getMaxParticipants(), Instant.now());
    }

    private void send(String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, routingKey, payload);
            log.info("Evenement publie : {} -> {}", routingKey, payload);
        } catch (AmqpException ex) {
            log.warn("Publication RabbitMQ impossible ({}): {}", routingKey, ex.getMessage());
        }
    }
}