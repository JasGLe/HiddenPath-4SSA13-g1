package com.hiddenpath.userreputationservice.events.outbox;

import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.events.EventEnvelopeReader;
import com.hiddenpath.userreputationservice.events.EventEnvelope;
import com.hiddenpath.userreputationservice.events.EventTestSupport;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class DomainEventOutboxTest {

    OutboxEventRepository repository = mock(OutboxEventRepository.class);
    DomainEventOutbox outbox = new DomainEventOutbox(repository, EventTestSupport.JSON);
    EventEnvelopeReader reader = new EventEnvelopeReader(EventTestSupport.JSON);

    UUID userId = UUID.randomUUID();

    OutboxEvent saved() {
        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    /** The stored envelope must be readable by any consumer, including ours. */
    EventEnvelope envelope(OutboxEvent row) {
        return reader.read(EventTestSupport.raw(row.getEnvelope()));
    }

    @Test
    void userStatusChanged_writesUnsentRowWithEnvelope() {
        outbox.onUserStatusChanged(new UserStatusChangedEvent(userId, UserStatus.ACTIVE, UserStatus.SUSPENDED,
                StatusChangeTrigger.AUTO_REPORT_THRESHOLD, 3L));

        OutboxEvent row = saved();
        assertThat(row.getRoutingKey()).isEqualTo("user.status-changed.v1");
        assertThat(row.getAggregateId()).isEqualTo(userId);
        assertThat(row.isSent()).isFalse();

        EventEnvelope e = envelope(row);
        assertThat(e.eventId()).isEqualTo(row.getEventId());
        assertThat(e.source()).isEqualTo("user-reputation-service");
        assertThat(e.occurredAt()).isNotNull();
        assertThat(e.payload().get("newStatus").asString()).isEqualTo("SUSPENDED");
        assertThat(e.payload().get("confirmedReports").asInt()).isEqualTo(3);
        assertThat(row.getEnvelope()).doesNotContain("email");
    }

    @Test
    void trustLevelChanged() {
        outbox.onTrustLevelChanged(new TrustLevelChangedEvent(userId, TrustLevel.BRONZE, TrustLevel.SILVER, 10, 4.2, 1));

        EventEnvelope e = envelope(saved());
        assertThat(e.routingKey()).isEqualTo("guide.trust-level-changed.v1");
        assertThat(e.payload().get("newLevel").asString()).isEqualTo("SILVER");
        assertThat(e.payload().get("direction").asString()).isEqualTo("UPGRADE");
    }

    @Test
    void reviewCreated_hasGuideIdForTheTrustRecompute() {
        UUID guideId = UUID.randomUUID();
        outbox.onReviewCreated(new ReviewCreatedEvent(UUID.randomUUID(), UUID.randomUUID(), guideId,
                userId, 4, "private comment"));

        OutboxEvent row = saved();
        assertThat(row.getRoutingKey()).isEqualTo("review.created.v1");
        assertThat(envelope(row).payload().get("guideId").asString()).isEqualTo(guideId.toString());
        assertThat(row.getEnvelope()).doesNotContain("private comment");
    }

    @Test
    void userCreated_and_guideApplicationDecided() {
        outbox.onUserCreated(new UserCreatedEvent(userId));
        outbox.onGuideApplicationDecided(new GuideApplicationDecidedEvent(UUID.randomUUID(), userId, true, "note"));

        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(repository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(OutboxEvent::getRoutingKey)
                .containsExactly("user.created.v1", "guide.application-decided.v1");
        assertThat(captor.getAllValues().get(1).getEnvelope()).contains("\"approved\":true").doesNotContain("note");
    }
}
