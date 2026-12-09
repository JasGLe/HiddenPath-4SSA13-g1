package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ExperienceEvents.ExperienceStatusChangedEvent;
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
        String routingKey = e.getStatus() == ExperienceStatus.PUBLISHED
                ? RabbitConfig.RK_PUBLISHED : RabbitConfig.RK_REJECTED;
        send(routingKey, new ExperienceStatusChangedEvent(
                e.getId(), e.getGuideId(), e.getStatus().name(), reason, Instant.now()));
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