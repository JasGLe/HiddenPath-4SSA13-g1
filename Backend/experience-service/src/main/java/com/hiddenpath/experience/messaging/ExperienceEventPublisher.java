package com.hiddenpath.experience.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
public class ExperienceEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(ExperienceEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    public ExperienceEventPublisher(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
    }

    public void publishSubmitted(Experience e, Long guideProfileId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("experienceId", e.getId());
        payload.put("guideId", e.getGuideId());
        payload.put("guideProfileId", guideProfileId);
        send(RabbitConfig.RK_SUBMITTED, RabbitConfig.TYPE_SUBMITTED, e.getId(), null, payload);
    }

    public void publishPublished(Experience e) {
        send(RabbitConfig.RK_PUBLISHED, RabbitConfig.TYPE_PUBLISHED, e.getId(), null, experiencePayload(e));
    }

    public void publishPublished(Experience e, UUID correlationId) {
        send(RabbitConfig.RK_PUBLISHED, RabbitConfig.TYPE_PUBLISHED, e.getId(), correlationId, experiencePayload(e));
    }

    public void publishUpdated(Experience e) {
        send(RabbitConfig.RK_UPDATED, RabbitConfig.TYPE_UPDATED, e.getId(), null, experiencePayload(e));
    }

    public void publishUnpublished(Experience e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("experienceId", e.getId());
        payload.put("guideId", e.getGuideId());
        send(RabbitConfig.RK_UNPUBLISHED, RabbitConfig.TYPE_UNPUBLISHED, e.getId(), null, payload);
    }

    public void publishDeleted(Experience e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("experienceId", e.getId());
        payload.put("guideId", e.getGuideId());
        send(RabbitConfig.RK_DELETED, RabbitConfig.TYPE_DELETED, e.getId(), null, payload);
    }

    public void publishRejected(Experience e, String reason) {
        publishRejected(e, reason, null);
    }

    public void publishRejected(Experience e, String reason, UUID correlationId) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("experienceId", e.getId());
        payload.put("guideId", e.getGuideId());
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

    private Map<String, Object> experiencePayload(Experience e) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("experienceId", e.getId());
        payload.put("guideId", e.getGuideId());
        payload.put("title", e.getTitle());
        payload.put("city", e.getCity());
        payload.put("status", e.getStatus().name());
        return payload;
    }

    private void send(String routingKey, String type, UUID aggregateId, UUID correlationId,
                      Map<String, Object> payload) {
        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(), type, RabbitConfig.V1, Instant.now(),
                RabbitConfig.SOURCE, aggregateId, correlationId, payload);
        try {
            byte[] body = objectMapper.writeValueAsBytes(envelope);
            MessageProperties props = new MessageProperties();
            props.setMessageId(envelope.eventId().toString());
            props.setType(routingKey);
            props.setAppId(RabbitConfig.SOURCE);
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setContentEncoding(StandardCharsets.UTF_8.name());
            props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            props.setTimestamp(Date.from(envelope.occurredAt()));
            rabbitTemplate.send(RabbitConfig.EXCHANGE, routingKey, new Message(body, props));
            log.info("Published {} for {} (event {})", routingKey, aggregateId, envelope.eventId());
        } catch (AmqpException ex) {
            log.warn("RabbitMQ publish failed ({}): {}", routingKey, ex.getMessage());
        } catch (Exception ex) {
            log.error("Failed to serialize event {}: {}", routingKey, ex.getMessage());
        }
    }
}
