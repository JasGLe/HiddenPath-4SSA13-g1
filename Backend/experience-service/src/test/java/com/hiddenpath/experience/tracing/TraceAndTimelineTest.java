package com.hiddenpath.experience.tracing;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.entities.ExperienceStatusHistory;
import com.hiddenpath.experience.entities.ProcessedEvent;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.RabbitConfig;
import com.hiddenpath.experience.outbox.OutboxEvent;
import com.hiddenpath.experience.outbox.OutboxRepository;
import com.hiddenpath.experience.outbox.OutboxStatus;
import com.hiddenpath.experience.repositories.ExperienceStatusHistoryRepository;
import com.hiddenpath.experience.repositories.ProcessedEventRepository;
import com.hiddenpath.experience.services.ExperienceTimelineService;
import com.hiddenpath.experience.tracing.TraceService.Trace;
import com.hiddenpath.experience.tracing.TraceService.TraceStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static com.hiddenpath.experience.support.TestUsers.GUIDE_A;
import static com.hiddenpath.experience.support.TestUsers.experience;
import static com.hiddenpath.experience.support.TestUsers.login;
import static com.hiddenpath.experience.support.TestUsers.logout;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TraceAndTimelineTest {

    private static final Instant T0 = Instant.parse("2026-12-30T10:00:00Z");

    private ExperienceStatusHistoryRepository history;
    private OutboxRepository outbox;
    private ProcessedEventRepository processed;
    private ExperienceTimelineService timeline;

    @BeforeEach
    void setUp() {
        history = mock(ExperienceStatusHistoryRepository.class);
        outbox = mock(OutboxRepository.class);
        processed = mock(ProcessedEventRepository.class);
        timeline = new ExperienceTimelineService(history);
    }

    @AfterEach
    void tearDown() {
        logout();
        MDC.clear();
    }

    private ExperienceStatusHistory saved() {
        ArgumentCaptor<ExperienceStatusHistory> row = ArgumentCaptor.forClass(ExperienceStatusHistory.class);
        verify(history).save(row.capture());
        return row.getValue();
    }

    @Test
    void statusChangeIsRecordedWithTheActorOfTheJwt() {
        login(GUIDE_A, "guide");
        Experience e = experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW);

        timeline.record(e, ExperienceStatus.DRAFT, "Soumission");

        ExperienceStatusHistory row = saved();
        assertThat(row.getFromStatus()).isEqualTo(ExperienceStatus.DRAFT);
        assertThat(row.getToStatus()).isEqualTo(ExperienceStatus.PENDING_REVIEW);
        assertThat(row.getActorId()).isEqualTo(GUIDE_A);
        assertThat(row.getCorrelationId()).isNotNull();
    }

    @Test
    void changeMadeByAnEventIsAttributedToTheSystemAndKeepsTheCorrelationId() {
        UUID correlationId = UUID.randomUUID();
        Experience e = experience(GUIDE_A, ExperienceStatus.REJECTED);

        timeline.record(e, ExperienceStatus.PENDING_REVIEW, "au moins une image requise", correlationId);

        ExperienceStatusHistory row = saved();
        assertThat(row.getActorId()).isNull();
        assertThat(row.getActorName()).isEqualTo(ExperienceTimelineService.SYSTEM_ACTOR);
        assertThat(row.getCorrelationId()).isEqualTo(correlationId);
    }

    @Test
    void unchangedStatusIsNotRecorded() {
        timeline.record(experience(GUIDE_A, ExperienceStatus.DRAFT), ExperienceStatus.DRAFT, "simple modification");

        verify(history, never()).save(any());
    }

    @Test
    void correlationIdComesFromTheLogContextWhenNotGiven() {
        UUID correlationId = UUID.randomUUID();
        MDC.put(Correlation.KEY, correlationId.toString());

        timeline.record(experience(GUIDE_A, ExperienceStatus.DRAFT), null, "Creation");

        assertThat(saved().getCorrelationId()).isEqualTo(correlationId);
    }

    @Test
    void nonUuidCorrelationHeaderIsMappedToAStableUuid() {
        assertThat(Correlation.parse("demo-soutenance")).isEqualTo(Correlation.parse(" demo-soutenance "));
    }

    @Test
    void traceMergesStatusOutboxAndConsumptionInTimeOrder() {
        UUID correlationId = UUID.randomUUID();
        UUID experienceId = UUID.randomUUID();
        ExperienceStatusHistory submitted = row(experienceId, ExperienceStatus.DRAFT,
                ExperienceStatus.PENDING_REVIEW, "guide1", T0);
        ExperienceStatusHistory rejected = row(experienceId, ExperienceStatus.PENDING_REVIEW,
                ExperienceStatus.REJECTED, "system", T0.plusMillis(900));
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setRoutingKey(RabbitConfig.RK_SUBMITTED);
        event.setStatus(OutboxStatus.SENT);
        event.setCreatedAt(T0.plusMillis(5));
        event.setSentAt(T0.plusMillis(400));
        ProcessedEvent consumed = new ProcessedEvent(RabbitConfig.Q_VALIDATION + ":" + event.getId());
        consumed.setProcessedAt(T0.plusMillis(800));
        when(history.findByCorrelationIdOrderByOccurredAtAsc(correlationId)).thenReturn(List.of(submitted, rejected));
        when(outbox.findByCorrelationIdOrderByCreatedAtAsc(correlationId)).thenReturn(List.of(event));
        when(processed.findByIdEndingWith(":" + event.getId())).thenReturn(List.of(consumed));

        Trace trace = new TraceService(history, outbox, processed).trace(correlationId);

        assertThat(trace.steps()).extracting(TraceStep::step).containsExactly(TraceService.STATUS_CHANGED,
                TraceService.EVENT_STORED, TraceService.EVENT_SENT, TraceService.EVENT_CONSUMED,
                TraceService.STATUS_CHANGED);
        assertThat(trace.durationMs()).isEqualTo(900);
        assertThat(trace.steps().get(3).detail()).contains(RabbitConfig.Q_VALIDATION);
        assertThat(trace.steps().get(0).detail()).contains("DRAFT -> PENDING_REVIEW");
    }

    @Test
    void eventWaitingForRabbitMqIsVisibleInTheTrace() {
        UUID correlationId = UUID.randomUUID();
        OutboxEvent event = new OutboxEvent();
        event.setId(UUID.randomUUID());
        event.setRoutingKey(RabbitConfig.RK_SUBMITTED);
        event.setCreatedAt(T0);
        event.setAttempts(3);
        event.setNextAttemptAt(T0.plusSeconds(8));
        event.setLastError("Connection refused");
        when(outbox.findByCorrelationIdOrderByCreatedAtAsc(correlationId)).thenReturn(List.of(event));

        Trace trace = new TraceService(history, outbox, processed).trace(correlationId);

        assertThat(trace.steps()).extracting(TraceStep::step)
                .containsExactly(TraceService.EVENT_STORED, TraceService.EVENT_NOT_SENT);
        assertThat(trace.steps().get(1).detail()).contains("PENDING").contains("Connection refused");
    }

    @Test
    void unknownCorrelationIdIs404() {
        TraceService service = new TraceService(history, outbox, processed);
        UUID unknown = UUID.randomUUID();

        assertThatThrownBy(() -> service.trace(unknown))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("404");
    }

    private static ExperienceStatusHistory row(UUID experienceId, ExperienceStatus from, ExperienceStatus to,
                                               String actor, Instant at) {
        ExperienceStatusHistory h = new ExperienceStatusHistory();
        h.setExperienceId(experienceId);
        h.setFromStatus(from);
        h.setToStatus(to);
        h.setActorName(actor);
        h.setOccurredAt(at);
        return h;
    }
}
