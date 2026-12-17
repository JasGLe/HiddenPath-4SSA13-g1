package com.hiddenpath.booking.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.booking.entity.Booking;
import com.hiddenpath.booking.entity.OutboxEvent;
import com.hiddenpath.booking.messaging.event.BookingEventPayload;
import com.hiddenpath.booking.messaging.event.EventEnvelope;
import com.hiddenpath.booking.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

    /** Enqueue a notification message on hiddenpath.notifications (existing format). */
    public void enqueueBookingEvent(Booking booking, String eventType, String routingKey) {
        BookingEventPayload payload = new BookingEventPayload(
                UUID.randomUUID(),
                eventType,
                MessagingNames.SOURCE,
                Instant.now(),
                booking.getId(),
                booking.getUserId(),
                booking.getExperienceId(),
                booking.getBookingDate(),
                booking.getStartTime(),
                booking.getNumberOfParticipants(),
                booking.getTotalPrice(),
                booking.getStatus()
        );

        OutboxEvent event = new OutboxEvent();
        event.setAggregateType("Booking");
        event.setAggregateId(booking.getId());
        event.setEventType(eventType);
        event.setExchangeName(MessagingNames.NOTIFICATION_EXCHANGE);
        event.setRoutingKey(routingKey);
        event.setPayload(serialize(payload));
        event.setStatus(OutboxEvent.OutboxStatus.PENDING);
        event.setCreatedAt(Instant.now());

        outboxEventRepository.save(event);
    }

    /** Enqueue a domain event on hiddenpath.events with standard envelope. */
    public void enqueueDomainEvent(Booking booking, String type, String routingKey,
                                   Map<String, Object> extraPayload) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("bookingId", booking.getId().toString());
        payload.put("userId", booking.getUserId().toString());
        payload.put("experienceId", booking.getExperienceId().toString());
        payload.put("bookingDate", booking.getBookingDate().toString());
        payload.put("numberOfParticipants", booking.getNumberOfParticipants());
        if (extraPayload != null) {
            payload.putAll(extraPayload);
        }

        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(),
                type,
                MessagingNames.V1,
                Instant.now(),
                MessagingNames.SOURCE,
                booking.getId(),
                payload
        );

        OutboxEvent event = new OutboxEvent();
        event.setAggregateType("Booking");
        event.setAggregateId(booking.getId());
        event.setEventType(type);
        event.setExchangeName(MessagingNames.DOMAIN_EXCHANGE);
        event.setRoutingKey(routingKey);
        event.setPayload(serialize(envelope));
        event.setStatus(OutboxEvent.OutboxStatus.PENDING);
        event.setCreatedAt(Instant.now());

        outboxEventRepository.save(event);
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event payload", ex);
        }
    }
}
