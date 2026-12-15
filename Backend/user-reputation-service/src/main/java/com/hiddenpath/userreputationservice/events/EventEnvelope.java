package com.hiddenpath.userreputationservice.events;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

/**
 * Common JSON envelope of every message on hiddenpath.events.
 * eventId is the idempotency key, payload is event specific (ids + the few fields consumers need).
 * Unknown fields (e.g. a correlationId added by another service) are ignored.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EventEnvelope(
        UUID eventId,
        String type,
        int version,
        Instant occurredAt,
        String source,
        UUID aggregateId,
        JsonNode payload) {

    public String routingKey() {
        return DomainEvents.routingKey(type, version);
    }
}
