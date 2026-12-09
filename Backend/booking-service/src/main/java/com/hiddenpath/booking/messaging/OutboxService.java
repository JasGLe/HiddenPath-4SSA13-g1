package com.hiddenpath.booking.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hiddenpath.booking.entity.Booking;
import com.hiddenpath.booking.entity.OutboxEvent;
import com.hiddenpath.booking.messaging.event.BookingEventPayload;
import com.hiddenpath.booking.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
    }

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

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize outbox event payload", ex);
        }
    }
}
