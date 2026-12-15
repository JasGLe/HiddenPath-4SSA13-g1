package com.hiddenpath.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hiddenpath.booking.entity.BookingStatus;
import com.hiddenpath.booking.entity.ExperienceSnapshot;
import com.hiddenpath.booking.entity.OutboxEvent;
import com.hiddenpath.booking.entity.ProcessedEvent;
import com.hiddenpath.booking.messaging.ExperienceEventConsumer;
import com.hiddenpath.booking.messaging.MessagingNames;
import com.hiddenpath.booking.messaging.OutboxPublisher;
import com.hiddenpath.booking.messaging.event.BookingEventPayload;
import com.hiddenpath.booking.messaging.event.EventEnvelope;
import com.hiddenpath.booking.repository.ExperienceSnapshotRepository;
import com.hiddenpath.booking.repository.OutboxEventRepository;
import com.hiddenpath.booking.repository.ProcessedEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MessagingTests {

    @Mock
    private ProcessedEventRepository processedEventRepository;
    @Mock
    private ExperienceSnapshotRepository experienceSnapshotRepository;
    @Mock
    private OutboxEventRepository outboxEventRepository;
    @Mock
    private RabbitTemplate rabbitTemplate;

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void experienceEventConsumer_isIdempotent() throws Exception {
        ExperienceEventConsumer consumer =
                new ExperienceEventConsumer(processedEventRepository, experienceSnapshotRepository, mapper);

        UUID expId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();

        EventEnvelope envelope = new EventEnvelope(
                eventId,
                "experience.published",
                1,
                Instant.now(),
                "experience-service",
                expId,
                Map.of(
                        "experienceId", expId.toString(),
                        "guideId", UUID.randomUUID().toString(),
                        "title", "Medina Walk",
                        "price", "45.00",
                        "maxParticipants", 10,
                        "durationMinutes", 90,
                        "city", "Tunis"
                )
        );

        byte[] body = mapper.writeValueAsBytes(envelope);
        Message message = new Message(body, new MessageProperties());

        when(processedEventRepository.existsById(eventId.toString())).thenReturn(false).thenReturn(true);
        when(experienceSnapshotRepository.findById(expId)).thenReturn(Optional.empty());

        consumer.handleExperienceEvent(message);
        consumer.handleExperienceEvent(message);

        verify(experienceSnapshotRepository, times(1)).save(any(ExperienceSnapshot.class));
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
    }

    @Test
    void experienceEventConsumer_handlesUnpublished() throws Exception {
        ExperienceEventConsumer consumer =
                new ExperienceEventConsumer(processedEventRepository, experienceSnapshotRepository, mapper);

        UUID expId = UUID.randomUUID();
        UUID eventId = UUID.randomUUID();

        EventEnvelope envelope = new EventEnvelope(
                eventId,
                "experience.unpublished",
                1,
                Instant.now(),
                "experience-service",
                expId,
                Map.of("experienceId", expId.toString(), "guideId", UUID.randomUUID().toString())
        );

        byte[] body = mapper.writeValueAsBytes(envelope);
        Message message = new Message(body, new MessageProperties());

        ExperienceSnapshot existing = new ExperienceSnapshot();
        existing.setExperienceId(expId);
        existing.setStatus("PUBLISHED");
        existing.setUpdatedAt(Instant.now());

        when(processedEventRepository.existsById(eventId.toString())).thenReturn(false);
        when(experienceSnapshotRepository.findById(expId)).thenReturn(Optional.of(existing));

        consumer.handleExperienceEvent(message);

        assertThat(existing.getStatus()).isEqualTo("UNPUBLISHED");
        verify(experienceSnapshotRepository).save(existing);
    }

    @Test
    void outboxPublisher_keepsEventPendingWhenRabbitMqUnavailable() throws Exception {
        OutboxPublisher publisher = new OutboxPublisher(outboxEventRepository, rabbitTemplate, mapper, 10);

        BookingEventPayload payload = new BookingEventPayload(
                UUID.randomUUID(),
                "BookingConfirmed",
                MessagingNames.SOURCE,
                Instant.now(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                LocalDate.now().plusDays(2),
                LocalTime.of(9, 0),
                2,
                new BigDecimal("200.00"),
                BookingStatus.CONFIRMED
        );

        OutboxEvent outbox = new OutboxEvent();
        outbox.setId(UUID.randomUUID());
        outbox.setEventType("BookingConfirmed");
        outbox.setExchangeName(MessagingNames.NOTIFICATION_EXCHANGE);
        outbox.setRoutingKey(MessagingNames.BOOKING_CONFIRMED_KEY);
        outbox.setPayload(mapper.writeValueAsString(payload));

        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxEvent.OutboxStatus.PENDING))
                .thenReturn(List.of(outbox));
        doThrow(new AmqpConnectException(new RuntimeException("RabbitMQ down")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        publisher.publishPendingEvents();

        assertThat(outbox.getStatus()).isEqualTo(OutboxEvent.OutboxStatus.PENDING);
        assertThat(outbox.getRetryCount()).isEqualTo(1);
        assertThat(outbox.getLastError()).contains("RabbitMQ down");
    }

    @Test
    void outboxPublisher_sendsDomainEventAsRawBytes() throws Exception {
        OutboxPublisher publisher = new OutboxPublisher(outboxEventRepository, rabbitTemplate, mapper, 10);

        EventEnvelope envelope = new EventEnvelope(
                UUID.randomUUID(),
                "booking.confirmed",
                1,
                Instant.now(),
                MessagingNames.SOURCE,
                UUID.randomUUID(),
                Map.of("bookingId", UUID.randomUUID().toString())
        );

        OutboxEvent outbox = new OutboxEvent();
        outbox.setId(UUID.randomUUID());
        outbox.setEventType("booking.confirmed");
        outbox.setExchangeName(MessagingNames.DOMAIN_EXCHANGE);
        outbox.setRoutingKey(MessagingNames.BOOKING_CONFIRMED_DOMAIN_KEY);
        outbox.setPayload(mapper.writeValueAsString(envelope));

        when(outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxEvent.OutboxStatus.PENDING))
                .thenReturn(List.of(outbox));

        publisher.publishPendingEvents();

        verify(rabbitTemplate).send(
                eq(MessagingNames.DOMAIN_EXCHANGE),
                eq(MessagingNames.BOOKING_CONFIRMED_DOMAIN_KEY),
                any(Message.class)
        );
        assertThat(outbox.getStatus()).isEqualTo(OutboxEvent.OutboxStatus.SENT);
    }
}
