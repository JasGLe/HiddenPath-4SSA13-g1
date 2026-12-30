package com.hiddenpath.experience.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ReliableEventProcessor.Outcome;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.repositories.ProcessedEventRepository;
import com.hiddenpath.experience.services.ExperienceArchivalService;
import com.hiddenpath.experience.validation.ExperienceValidationEngine;
import com.hiddenpath.experience.validation.ValidationReport;
import com.hiddenpath.experience.validation.ValidationReportCodec;
import com.hiddenpath.experience.validation.rules.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static com.hiddenpath.experience.support.TestUsers.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MessagingTest {

    private final ObjectMapper json = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private ProcessedEventRepository processed;
    private RabbitTemplate rabbit;
    private ReliableEventProcessor processor;
    private ExperienceRepository experiences;
    private ExperienceEventPublisher publisher;
    private final com.hiddenpath.experience.services.ExperienceTimelineService timeline =
            mock(com.hiddenpath.experience.services.ExperienceTimelineService.class);
    private final Set<String> seen = new HashSet<>();

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        processed = mock(ProcessedEventRepository.class);
        when(processed.existsById(anyString())).thenAnswer(i -> seen.contains(i.<String>getArgument(0)));
        when(processed.saveAndFlush(any())).thenAnswer(i -> {
            seen.add(i.<com.hiddenpath.experience.entities.ProcessedEvent>getArgument(0).getId());
            return i.getArgument(0);
        });
        TransactionTemplate tx = mock(TransactionTemplate.class);
        when(tx.execute(any())).thenAnswer(i -> {
            Set<String> before = new HashSet<>(seen);
            try {
                return ((TransactionCallback<Object>) i.getArgument(0)).doInTransaction(new SimpleTransactionStatus());
            } catch (RuntimeException ex) {
                // rollback: the claim of the event is released with the failed handler
                seen.clear();
                seen.addAll(before);
                throw ex;
            }
        });
        rabbit = mock(RabbitTemplate.class);
        processor = new ReliableEventProcessor(json, processed, tx, rabbit, 3, 0);
        experiences = mock(ExperienceRepository.class);
        publisher = mock(ExperienceEventPublisher.class);
        when(experiences.save(any(Experience.class))).thenAnswer(i -> i.getArgument(0));
        when(experiences.findForUpdate(any())).thenAnswer(i -> experiences.findById(i.getArgument(0)));
    }

    private Message message(UUID eventId, Map<String, Object> payload) throws Exception {
        EventEnvelope env = new EventEnvelope(eventId, "experience.submitted", 1, Instant.now(),
                "experience-service", UUID.randomUUID(), null, payload);
        return new Message(json.writeValueAsBytes(env), new MessageProperties());
    }

    private ExperienceValidationListener validationListener() {
        ExperienceValidationEngine engine = new ExperienceValidationEngine(List.of(
                new TitleRule(), new DescriptionRule(), new PriceRule(), new CapacityRule(),
                new LocationRule(), new CoverImageRule(), new DuplicateTitleRule()), experiences);
        return new ExperienceValidationListener(experiences, publisher, processor, engine,
                new ValidationReportCodec(json), timeline);
    }

    @Test
    void validExperienceIsPublished() throws Exception {
        Experience e = withImage(experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW));
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        UUID eventId = UUID.randomUUID();

        validationListener().onSubmitted(message(eventId, Map.of("experienceId", e.getId().toString())));

        assertThat(e.getStatus()).isEqualTo(ExperienceStatus.PUBLISHED);
        verify(publisher).publishStatusChanged(eq(e), eq("Validation automatique reussie"), eq(eventId), any(ValidationReport.class));
        assertThat(e.getValidationReport()).contains("\"accepted\":true");
    }

    @Test
    void experienceWithoutImageIsRejectedWithReason() throws Exception {
        Experience e = experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW);
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));

        validationListener().onSubmitted(message(UUID.randomUUID(), Map.of("experienceId", e.getId().toString())));

        assertThat(e.getStatus()).isEqualTo(ExperienceStatus.REJECTED);
        ArgumentCaptor<String> reason = ArgumentCaptor.forClass(String.class);
        verify(publisher).publishStatusChanged(eq(e), reason.capture(), any(), any(ValidationReport.class));
        assertThat(reason.getValue()).contains("au moins une image requise");
        assertThat(e.getRejectionReason()).contains("au moins une image requise");
        assertThat(e.getValidationReport()).contains("COVER_IMAGE").contains("suggestion");
    }

    @Test
    void sameEventTwiceIsProcessedOnce() throws Exception {
        Experience e = withImage(experience(GUIDE_A, ExperienceStatus.PENDING_REVIEW));
        when(experiences.findById(e.getId())).thenReturn(Optional.of(e));
        Message m = message(UUID.randomUUID(), Map.of("experienceId", e.getId().toString()));

        assertThat(processor.process(m, RabbitConfig.Q_VALIDATION, validationListener()::handle)).isEqualTo(Outcome.PROCESSED);
        e.setStatus(ExperienceStatus.PENDING_REVIEW); // even if the state allowed it again
        assertThat(processor.process(m, RabbitConfig.Q_VALIDATION, validationListener()::handle)).isEqualTo(Outcome.DUPLICATE);
        verify(publisher, times(1)).publishStatusChanged(any(), any(), any(), any());
    }

    @Test
    void invalidJsonGoesToDlqWithoutRetry() {
        Message m = new Message("{not json".getBytes(), new MessageProperties());
        assertThat(processor.process(m, RabbitConfig.Q_VALIDATION, env -> { throw new IllegalStateException(); }))
                .isEqualTo(Outcome.DEAD_LETTERED);
        verify(rabbit).send(eq(RabbitConfig.DLX), eq(RabbitConfig.Q_VALIDATION_DLQ), any(Message.class));
    }

    @Test
    void missingExperienceIdGoesToDlqImmediately() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Message m = message(UUID.randomUUID(), Map.of("other", "x"));
        Outcome o = processor.process(m, RabbitConfig.Q_VALIDATION, env -> {
            calls.incrementAndGet();
            validationListener().handle(env);
        });
        assertThat(o).isEqualTo(Outcome.DEAD_LETTERED);
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void technicalFailureIsRetriedThreeTimesThenDeadLettered() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        Message m = message(UUID.randomUUID(), Map.of("experienceId", UUID.randomUUID().toString()));
        Outcome o = processor.process(m, RabbitConfig.Q_VALIDATION, env -> {
            calls.incrementAndGet();
            throw new IllegalStateException("database down");
        });
        assertThat(o).isEqualTo(Outcome.DEAD_LETTERED);
        assertThat(calls.get()).isEqualTo(3);
        verify(rabbit).send(eq(RabbitConfig.DLX), eq(RabbitConfig.Q_VALIDATION_DLQ), any(Message.class));
    }

    @Test
    void guideSuspendedArchivesPublishedExperiences() throws Exception {
        ExperienceArchivalService archival = mock(ExperienceArchivalService.class);
        Experience e = experience(GUIDE_A, ExperienceStatus.ARCHIVED);
        when(archival.archivePublishedByGuide(GUIDE_A)).thenReturn(List.of(e));
        GuideSuspendedListener listener = new GuideSuspendedListener(archival, publisher, processor, timeline);

        listener.onGuideSuspended(message(UUID.randomUUID(), Map.of("guideId", GUIDE_A.toString(), "reason", "fraude")));

        verify(archival).archivePublishedByGuide(GUIDE_A);
        verify(publisher).publishUnpublished(eq(e), eq(ExperienceEventPublisher.CAUSE_GUIDE_SUSPENDED), any());
        verify(publisher).publishArchived(eq(e), eq("fraude"), any());
    }

    @Test
    void publisherAddsCorrelationIdAndActorButNoToken() throws Exception {
        login(GUIDE_A, "guide");
        try {
            com.hiddenpath.experience.outbox.OutboxRepository outbox = mock(com.hiddenpath.experience.outbox.OutboxRepository.class);
            ExperienceEventPublisher real = new ExperienceEventPublisher(outbox, json);
            Experience e = experience(GUIDE_A, ExperienceStatus.ARCHIVED);
            real.publishArchived(e, "Guide suspendu", null);
            ArgumentCaptor<com.hiddenpath.experience.outbox.OutboxEvent> sent =
                ArgumentCaptor.forClass(com.hiddenpath.experience.outbox.OutboxEvent.class);
        verify(outbox).save(sent.capture());
        assertThat(sent.getValue().getRoutingKey()).isEqualTo(RabbitConfig.RK_ARCHIVED);
        EventEnvelope env = json.readValue(sent.getValue().getPayload(), EventEnvelope.class);
            assertThat(env.correlationId()).isNotNull();
            assertThat(env.payload()).containsEntry("actorId", GUIDE_A.toString())
                    .containsEntry("reason", "Guide suspendu")
                    .containsEntry("guideId", GUIDE_A.toString());
            assertThat(sent.getValue().getPayload()).doesNotContain("token");
        } finally {
            logout();
        }
    }

    @Test
    void rejectedEventCarriesTheExplainedViolations() throws Exception {
        com.hiddenpath.experience.outbox.OutboxRepository outbox = mock(com.hiddenpath.experience.outbox.OutboxRepository.class);
            ExperienceEventPublisher real = new ExperienceEventPublisher(outbox, json);
        Experience e = experience(GUIDE_A, ExperienceStatus.REJECTED);
        ValidationReport report = ValidationReport.of(List.of(
                new com.hiddenpath.experience.validation.RuleViolation("COVER_IMAGE",
                        com.hiddenpath.experience.validation.Severity.BLOCKING, "images",
                        "au moins une image requise", "Ajoutez une photo")), 7);

        real.publishStatusChanged(e, report.blockingSummary(), UUID.randomUUID(), report);

        ArgumentCaptor<com.hiddenpath.experience.outbox.OutboxEvent> sent =
                ArgumentCaptor.forClass(com.hiddenpath.experience.outbox.OutboxEvent.class);
        verify(outbox).save(sent.capture());
        assertThat(sent.getValue().getRoutingKey()).isEqualTo(RabbitConfig.RK_REJECTED);
        EventEnvelope env = json.readValue(sent.getValue().getPayload(), EventEnvelope.class);
        assertThat(env.payload()).containsEntry("reason", "au moins une image requise")
                .containsEntry("blockingCount", 1)
                .containsKey("violations");
        assertThat(sent.getValue().getPayload()).contains("\"suggestion\":\"Ajoutez une photo\"");
    }
}
