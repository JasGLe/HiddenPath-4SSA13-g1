package com.hiddenpath.userreputationservice.events.consumer;

import com.hiddenpath.userreputationservice.events.EventEnvelope;
import com.hiddenpath.userreputationservice.events.EventEnvelopeReader;
import com.hiddenpath.userreputationservice.events.EventTestSupport;
import com.hiddenpath.userreputationservice.events.inbox.IdempotentConsumer;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshot;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshotRepository;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.service.TrustLevelService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ExperienceEventsListenerTest {

    IdempotentConsumer idempotent = mock(IdempotentConsumer.class);
    ExperienceSnapshotRepository snapshots = mock(ExperienceSnapshotRepository.class);
    TrustLevelService trustLevelService = mock(TrustLevelService.class);
    TransactionTemplate tx = mock(TransactionTemplate.class);
    ExperienceEventsListener listener = new ExperienceEventsListener(
            new EventEnvelopeReader(EventTestSupport.JSON), idempotent, snapshots, trustLevelService, tx);

    UUID experienceId = UUID.randomUUID(), guideId = UUID.randomUUID();
    Instant t0 = Instant.parse("2026-12-14T10:00:00Z");
    Map<String, Object> payload = Map.of("experienceId", experienceId, "guideId", guideId,
            "title", "Medina by night", "city", "Tunis");

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(tx.execute(any())).thenAnswer(inv -> ((TransactionCallback<Object>) inv.getArgument(0)).doInTransaction(null));
        when(idempotent.firstTime(any(), any(EventEnvelope.class))).thenReturn(true);
        when(snapshots.findById(experienceId)).thenReturn(Optional.empty());
    }

    @Test
    void published_savesSnapshotAndRecomputesTrustLevel() {
        listener.onMessage(EventTestSupport.message(UUID.randomUUID(), "experience.published", t0, payload));

        ArgumentCaptor<ExperienceSnapshot> captor = ArgumentCaptor.forClass(ExperienceSnapshot.class);
        verify(snapshots).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("PUBLISHED");
        assertThat(captor.getValue().getCity()).isEqualTo("Tunis");
        verify(trustLevelService).recompute(guideId);
    }

    @Test
    void duplicate_noSnapshotNoRecompute() {
        when(idempotent.firstTime(any(), any())).thenReturn(false);

        listener.onMessage(EventTestSupport.message("experience.unpublished", payload));

        verify(snapshots, never()).save(any());
        verifyNoInteractions(trustLevelService);
    }

    @Test
    void afterDeleted_ignored() {
        when(snapshots.findById(experienceId)).thenReturn(Optional.of(ExperienceSnapshot.builder()
                .experienceId(experienceId).status(ExperienceSnapshot.DELETED).lastEventAt(t0).build()));

        listener.onMessage(EventTestSupport.message(UUID.randomUUID(), "experience.published", t0.plusSeconds(5), payload));

        verify(snapshots, never()).save(any());
        verifyNoInteractions(trustLevelService);
    }

    @Test
    void recomputeFailure_doesNotFailTheMessage() {
        doThrow(new BadRequestException("Need at least 3 reviews")).when(trustLevelService).recompute(guideId);
        assertThatCode(() -> listener.onMessage(EventTestSupport.message("experience.deleted", payload)))
                .doesNotThrowAnyException();

        doThrow(new IllegalStateException("experience-service down")).when(trustLevelService).recompute(guideId);
        assertThatCode(() -> listener.onMessage(EventTestSupport.message("experience.deleted", payload)))
                .doesNotThrowAnyException();
    }
}
