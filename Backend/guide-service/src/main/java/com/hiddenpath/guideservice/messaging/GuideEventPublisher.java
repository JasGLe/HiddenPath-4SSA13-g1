package com.hiddenpath.guideservice.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.guideservice.messaging.event.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.context.ApplicationEventPublisher;
@Component
public class GuideEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(GuideEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public GuideEventPublisher(
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onGuideProfileCreated(GuideProfileCreatedEvent event) {
        publish(MessagingNames.GUIDE_PROFILE_CREATED, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onGuideAvailabilityUpdated(
            GuideAvailabilityUpdatedEvent event) {
        publish(MessagingNames.GUIDE_AVAILABILITY_UPDATED, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onGuideUnavailabilityDeclared(
            GuideUnavailabilityDeclaredEvent event) {
        publish(MessagingNames.GUIDE_UNAVAILABILITY_DECLARED, event);
    }

    private void publish(String routingKey, Object event) {
        try {
            String payload = objectMapper.writeValueAsString(event);

            rabbitTemplate.convertAndSend(
                    MessagingNames.EXCHANGE,
                    routingKey,
                    payload
            );

            log.info("Guide event published: {}", routingKey);

        } catch (JsonProcessingException | AmqpException exception) {
            log.error(
                    "Could not publish Guide event: {}",
                    routingKey,
                    exception
            );
        }
    }
}