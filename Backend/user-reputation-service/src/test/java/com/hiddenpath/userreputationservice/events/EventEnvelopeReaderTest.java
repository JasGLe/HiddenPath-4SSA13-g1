package com.hiddenpath.userreputationservice.events;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EventEnvelopeReaderTest {

    EventEnvelopeReader reader = new EventEnvelopeReader(EventTestSupport.JSON);

    @Test
    void readsHandPublishedEvent_withUnknownFields() {
        UUID id = UUID.randomUUID();
        EventEnvelope e = reader.read(EventTestSupport.raw("""
                {"eventId":"%s","type":"booking.completed","version":1,
                 "occurredAt":"2026-12-14T10:00:00Z","source":"postman","correlationId":null,
                 "payload":{"bookingId":"%s","extra":"ignored"}}""".formatted(id, id)));

        assertThat(e.eventId()).isEqualTo(id);
        assertThat(e.routingKey()).isEqualTo("booking.completed.v1");
        assertThat(e.payload().get("bookingId").asString()).isEqualTo(id.toString());
    }

    @Test
    void invalidJson_rejected() {
        assertThatThrownBy(() -> reader.read(EventTestSupport.raw("not json")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void missingEventIdOrPayload_rejected() {
        assertThatThrownBy(() -> reader.read(EventTestSupport.raw("{\"type\":\"booking.completed\",\"version\":1}")))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
    }

    @Test
    void unknownVersion_rejected() {
        assertThatThrownBy(() -> reader.read(EventTestSupport.raw("""
                {"eventId":"%s","type":"booking.completed","version":2,"payload":{}}""".formatted(UUID.randomUUID()))))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class)
                .hasMessageContaining("Unsupported version 2");
    }
}
