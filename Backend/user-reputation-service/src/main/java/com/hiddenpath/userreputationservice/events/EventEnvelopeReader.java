package com.hiddenpath.userreputationservice.events;

import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Reads incoming events from the raw AMQP body, so a message published by hand (RabbitMQ UI,
 * Postman) works even without a content_type property. A message that can never be processed
 * (invalid JSON, missing fields, unknown version) is rejected: it goes to the DLQ without retry.
 */
@Component
@RequiredArgsConstructor
public class EventEnvelopeReader {

    private final JsonMapper jsonMapper;

    public EventEnvelope read(Message message) {
        EventEnvelope envelope;
        try {
            envelope = jsonMapper.readValue(message.getBody(), EventEnvelope.class);
        } catch (JacksonException e) {
            throw new AmqpRejectAndDontRequeueException("Invalid event JSON: " + e.getOriginalMessage());
        }
        if (envelope == null || envelope.eventId() == null || envelope.type() == null
                || envelope.payload() == null || envelope.payload().isNull()) {
            throw new AmqpRejectAndDontRequeueException("Event without eventId, type or payload");
        }
        if (envelope.version() != DomainEvents.V1) {
            throw new AmqpRejectAndDontRequeueException(
                    "Unsupported version " + envelope.version() + " of " + envelope.type());
        }
        return envelope;
    }

    /** Maps the payload to the consumer's own record; missing required fields reject the message. */
    public <T> T payload(EventEnvelope envelope, Class<T> type) {
        try {
            return jsonMapper.treeToValue(envelope.payload(), type);
        } catch (JacksonException e) {
            throw new AmqpRejectAndDontRequeueException(
                    "Invalid payload for " + envelope.type() + ": " + e.getOriginalMessage());
        }
    }
}
