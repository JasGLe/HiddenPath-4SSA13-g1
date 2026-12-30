package com.hiddenpath.booking.messaging.event;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
public record EventEnvelope(
        UUID eventId,
        String type,
        int version,
        Instant occurredAt,
        String source,
        UUID aggregateId,
        Map<String, Object> payload
) {}
