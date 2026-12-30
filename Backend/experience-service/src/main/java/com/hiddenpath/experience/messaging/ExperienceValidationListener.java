package com.hiddenpath.experience.messaging;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.messaging.ReliableEventProcessor.InvalidEventException;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.services.ExperienceTimelineService;
import com.hiddenpath.experience.validation.ExperienceValidationEngine;
import com.hiddenpath.experience.validation.ValidationReport;
import com.hiddenpath.experience.validation.ValidationReportCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Async feature 1 - explainable automatic moderation: experience.submitted.v1 -> rules engine ->
 * PUBLISHED or REJECTED. The structured report (rule, severity, message, suggestion) is stored on the
 * experience and sent in experience.rejected.v1 so that the guide knows exactly what to fix.
 */
@Component
public class ExperienceValidationListener {

    public static final String ACCEPTED_REASON = "Validation automatique reussie";
    private static final Logger log = LoggerFactory.getLogger(ExperienceValidationListener.class);

    private final ExperienceRepository experienceRepository;
    private final ExperienceEventPublisher publisher;
    private final ReliableEventProcessor processor;
    private final ExperienceValidationEngine engine;
    private final ValidationReportCodec codec;
    private final ExperienceTimelineService timeline;

    public ExperienceValidationListener(ExperienceRepository experienceRepository,
                                        ExperienceEventPublisher publisher,
                                        ReliableEventProcessor processor,
                                        ExperienceValidationEngine engine,
                                        ValidationReportCodec codec,
                                        ExperienceTimelineService timeline) {
        this.experienceRepository = experienceRepository;
        this.publisher = publisher;
        this.processor = processor;
        this.engine = engine;
        this.codec = codec;
        this.timeline = timeline;
    }

    @RabbitListener(queues = RabbitConfig.Q_VALIDATION)
    public void onSubmitted(Message message) {
        processor.process(message, RabbitConfig.Q_VALIDATION, this::handle);
    }

    /** Runs inside the processor's transaction. */
    void handle(EventEnvelope envelope) {
        UUID experienceId = uuid(envelope, "experienceId");
        // locked: an administrator may publish or reject the same experience at the same time
        Experience e = experienceRepository.findForUpdate(experienceId).orElse(null);
        if (e == null) {
            log.warn("Validation ignoree : experience {} introuvable", experienceId);
            return;
        }
        if (e.getStatus() != ExperienceStatus.PENDING_REVIEW) {
            log.info("Validation ignoree : experience {} au statut {}", e.getId(), e.getStatus());
            return;
        }
        ValidationReport report = engine.evaluate(e);
        String reason;
        if (report.accepted()) {
            e.setStatus(ExperienceStatus.PUBLISHED);
            e.setRejectionReason(null);
            reason = ACCEPTED_REASON;
        } else {
            e.setStatus(ExperienceStatus.REJECTED);
            reason = report.blockingSummary();
            e.setRejectionReason(reason);
        }
        e.setValidationReport(codec.write(report));
        experienceRepository.save(e);
        log.info("Moderation de {} : {} ({} bloquante(s), {} avertissement(s))", e.getId(), e.getStatus(),
                report.blockingCount(), report.warningCount());
        // correlationId = submitted eventId: the whole submit -> validation -> notification chain is traceable
        UUID correlationId = envelope.correlationId() == null ? envelope.eventId() : envelope.correlationId();
        timeline.record(e, ExperienceStatus.PENDING_REVIEW, reason, correlationId);
        publisher.publishStatusChanged(e, reason, correlationId, report);
    }

    static UUID uuid(EventEnvelope envelope, String field) {
        Object value = envelope.payload().get(field);
        if (value == null) {
            throw new InvalidEventException("missing " + field + " in payload");
        }
        try {
            return UUID.fromString(value.toString());
        } catch (IllegalArgumentException ex) {
            throw new InvalidEventException("invalid " + field + ": " + value);
        }
    }
}
