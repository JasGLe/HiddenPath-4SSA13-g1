package com.hiddenpath.booking;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hiddenpath.booking.entity.BookingStatus;
import com.hiddenpath.booking.entity.ExperienceSnapshot;
import com.hiddenpath.booking.entity.OutboxEvent;
import com.hiddenpath.booking.entity.ProcessedEvent;
import com.hiddenpath.booking.messaging.ExperiencePublishedConsumer;
import com.hiddenpath.booking.messaging.MessagingNames;
import com.hiddenpath.booking.messaging.OutboxPublisher;
import com.hiddenpath.booking.messaging.event.BookingEventPayload;
import com.hiddenpath.booking.messaging.event.ExperiencePublishedEvent;
import com.hiddenpath.booking.repository.ExperienceSnapshotRepository;
import com.hiddenpath.booking.repository.OutboxEventRepository;
import com.hiddenpath.booking.repository.ProcessedEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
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

    @Test
    void experiencePublishedConsumer_isIdempotent() {
        ExperiencePublishedConsumer consumer =
                new ExperiencePublishedConsumer(processedEventRepository, experienceSnapshotRepository);

        UUID expId = UUID.randomUUID();
        ExperiencePublishedEvent event = new ExperiencePublishedEvent(
                "evt-123",
                expId,
                UUID.randomUUID(),
                "Medina Walk",
                new BigDecimal("45.00"),
                10,
                90,
                "PUBLISHED"
        );

        when(processedEventRepository.existsById("evt-123")).thenReturn(false).thenReturn(true);
        when(experienceSnapshotRepository.findById(expId)).thenReturn(Optional.empty());

        consumer.handleExperiencePublished(event);
        consumer.handleExperiencePublished(event);

        verify(experienceSnapshotRepository, times(1)).save(any(ExperienceSnapshot.class));
        verify(processedEventRepository, times(1)).save(any(ProcessedEvent.class));
    }

    @Test
    void outboxPublisher_keepsEventPendingWhenRabbitMqUnavailable() throws Exception {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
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
}
