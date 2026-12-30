package com.hiddenpath.userreputationservice.events;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Builds AMQP messages like the ones another service (or Postman) would publish. */
public final class EventTestSupport {

    public static final JsonMapper JSON = JsonMapper.builder().build();

    private EventTestSupport() {}

    public static Message message(String type, Map<String, ?> payload) {
        return message(UUID.randomUUID(), type, Instant.now(), payload);
    }

    public static Message message(UUID eventId, String type, Instant occurredAt, Map<String, ?> payload) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("type", type);
        envelope.put("version", 1);
        envelope.put("occurredAt", occurredAt);
        envelope.put("source", "test");
        envelope.put("payload", payload);
        return raw(JSON.writeValueAsString(envelope));
    }

    /** No content_type on purpose: like a message published by hand in the RabbitMQ UI. */
    public static Message raw(String body) {
        return new Message(body.getBytes(StandardCharsets.UTF_8), new MessageProperties());
    }
}
