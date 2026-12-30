package com.hiddenpath.experience.outbox;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hiddenpath.experience.messaging.EventEnvelope;
import com.hiddenpath.experience.messaging.RabbitConfig;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.ConnectException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxRelayTest {

    private static final Instant NOW = Instant.parse("2026-12-30T10:00:00Z");

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private OutboxRepository repository;
    private RabbitTemplate rabbit;
    private SimpleMeterRegistry meters;
    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        repository = mock(OutboxRepository.class);
        rabbit = mock(RabbitTemplate.class);
        meters = new SimpleMeterRegistry();
        @SuppressWarnings("unchecked")
        ObjectProvider<MeterRegistry> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(meters);
        relay = new OutboxRelay(repository, rabbit, json, mock(TransactionTemplate.class), 50, 3, 60, 72, provider);
    }

    private OutboxEvent pending() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        EventEnvelope envelope = new EventEnvelope(eventId, "experience.submitted", 1, NOW, RabbitConfig.SOURCE,
                UUID.randomUUID(), correlationId, Map.of("experienceId", "x"));
        OutboxEvent e = new OutboxEvent();
        e.setId(eventId);
        e.setRoutingKey(RabbitConfig.RK_SUBMITTED);
        e.setType("experience.submitted");
        e.setCorrelationId(correlationId);
        e.setPayload(json.writeValueAsString(envelope));
        e.setCreatedAt(NOW);
        e.setNextAttemptAt(NOW);
        return e;
    }

    @Test
    void pendingEventIsSentWithItsIdsAndMarkedSent() throws Exception {
        OutboxEvent event = pending();
        when(repository.lockNextBatch(NOW, 50)).thenReturn(List.of(event));

        assertThat(relay.sendBatch(NOW)).isEqualTo(1);

        ArgumentCaptor<Message> sent = ArgumentCaptor.forClass(Message.class);
        verify(rabbit).send(eq(RabbitConfig.EXCHANGE), eq(RabbitConfig.RK_SUBMITTED), sent.capture());
        assertThat(sent.getValue().getMessageProperties().getMessageId()).isEqualTo(event.getId().toString());
        assertThat(sent.getValue().getMessageProperties().getCorrelationId())
                .isEqualTo(event.getCorrelationId().toString());
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.SENT);
        assertThat(event.getSentAt()).isEqualTo(NOW);
        assertThat(meters.counter("experience.outbox.events", "outcome", "sent").count()).isEqualTo(1);
    }

    @Test
    void brokerDownKeepsTheEventPendingWithExponentialBackoff() throws Exception {
        OutboxEvent event = pending();
        when(repository.lockNextBatch(any(), anyInt())).thenReturn(List.of(event));
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(rabbit).send(any(String.class), any(String.class), any(Message.class));

        assertThat(relay.sendBatch(NOW)).isZero();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getAttempts()).isEqualTo(1);
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(1));
        assertThat(event.getLastError()).contains("Connection refused");

        relay.sendBatch(NOW);
        assertThat(event.getNextAttemptAt()).isEqualTo(NOW.plusSeconds(2));
    }

    @Test
    void eventIsFailedAfterMaxAttempts() throws Exception {
        OutboxEvent event = pending();
        event.setAttempts(2);

        relay.scheduleRetry(event, NOW, "still down");

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
        assertThat(meters.counter("experience.outbox.events", "outcome", "failed").count()).isEqualTo(1);
    }

    @Test
    void corruptedPayloadIsRetriedNotLost() throws Exception {
        OutboxEvent event = pending();
        event.setPayload("{broken");

        assertThat(relay.sendOne(event, NOW)).isFalse();
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PENDING);
        assertThat(event.getAttempts()).isEqualTo(1);
    }

    @Test
    void backoffIsCapped() {
        assertThat(relay.backoff(1)).isEqualTo(Duration.ofSeconds(1));
        assertThat(relay.backoff(4)).isEqualTo(Duration.ofSeconds(8));
        assertThat(relay.backoff(30)).isEqualTo(Duration.ofSeconds(60));
    }

    @Test
    void statsCountEveryStatusAndTheOldestPendingAge() {
        OutboxEvent old = new OutboxEvent();
        old.setCreatedAt(Instant.now().minusSeconds(120));
        when(repository.countByStatus(OutboxStatus.PENDING)).thenReturn(4L);
        when(repository.countByStatus(OutboxStatus.SENT)).thenReturn(10L);
        when(repository.countByStatus(OutboxStatus.FAILED)).thenReturn(1L);
        when(repository.findFirstByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING))
                .thenReturn(java.util.Optional.of(old));
        @SuppressWarnings("unchecked")
        ObjectProvider<MeterRegistry> none = mock(ObjectProvider.class);

        OutboxStats stats = new OutboxService(repository, none).stats();

        assertThat(stats.pending()).isEqualTo(4);
        assertThat(stats.sent()).isEqualTo(10);
        assertThat(stats.failed()).isEqualTo(1);
        assertThat(stats.oldestPendingAgeSeconds()).isBetween(119L, 125L);
    }
}
