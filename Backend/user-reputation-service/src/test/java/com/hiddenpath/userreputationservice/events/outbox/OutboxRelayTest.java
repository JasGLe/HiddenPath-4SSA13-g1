package com.hiddenpath.userreputationservice.events.outbox;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.core.RabbitOperations;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.net.ConnectException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OutboxRelayTest {

    OutboxEventRepository repository = mock(OutboxEventRepository.class);
    RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    RabbitOperations ops = mock(RabbitOperations.class);
    OutboxRelay relay = new OutboxRelay(repository, rabbitTemplate, 50, 7);

    OutboxEvent first = row("user.status-changed.v1"), second = row("review.created.v1");

    static OutboxEvent row(String key) {
        return OutboxEvent.builder().eventId(UUID.randomUUID()).type(key.substring(0, key.lastIndexOf(".v")))
                .routingKey(key).envelope("{\"eventId\":\"x\"}").createdAt(Instant.now()).build();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(repository.lockNextBatch(50)).thenReturn(List.of(first, second));
        when(rabbitTemplate.invoke(any())).thenAnswer(inv ->
                ((RabbitOperations.OperationsCallback<Object>) inv.getArgument(0)).doInRabbit(ops));
    }

    @Test
    void sendsWithConfirmAndMarksSent() {
        assertThat(relay.relay()).isEqualTo(2);

        verify(ops).send(eq("hiddenpath.events"), eq("user.status-changed.v1"),
                argThat((Message m) -> m.getMessageProperties().getMessageId().equals(first.getEventId().toString())
                        && "application/json".equals(m.getMessageProperties().getContentType())));
        verify(ops, times(2)).waitForConfirmsOrDie(OutboxRelay.CONFIRM_TIMEOUT_MS);
        assertThat(first.isSent()).isTrue();
        assertThat(second.isSent()).isTrue();
    }

    @Test
    void userToken_sentAsHeaderThenErased() {
        first.setAuthToken("user-jwt");

        relay.relay();

        verify(ops).send(eq("hiddenpath.events"), eq("user.status-changed.v1"),
                argThat((Message m) -> "Bearer user-jwt".equals(m.getMessageProperties().getHeader("Authorization"))));
        verify(ops).send(eq("hiddenpath.events"), eq("review.created.v1"),
                argThat((Message m) -> m.getMessageProperties().getHeader("Authorization") == null));
        assertThat(first.getAuthToken()).isNull();
    }

    @Test
    void brokerDown_keepsRowsForTheNextRun() {
        doThrow(new AmqpConnectException(new ConnectException("Connection refused")))
                .when(ops).send(anyString(), anyString(), any(Message.class));

        assertThat(relay.relay()).isZero();

        assertThat(first.isSent()).isFalse();
        assertThat(first.getAttempts()).isEqualTo(1);
        assertThat(first.getLastError()).contains("Connection refused");
        assertThat(second.getAttempts()).isZero(); // stopped at the first failure
        verify(ops, times(1)).send(anyString(), anyString(), any(Message.class));
    }
}
