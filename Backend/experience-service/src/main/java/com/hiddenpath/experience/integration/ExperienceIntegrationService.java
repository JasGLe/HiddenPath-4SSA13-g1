package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.enums.ExperienceStatus;
import com.hiddenpath.experience.integration.IntegrationDtos.*;
import com.hiddenpath.experience.messaging.ExperienceEventPublisher;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import com.hiddenpath.experience.services.ExperienceService;
import com.hiddenpath.experience.services.ExperienceTimelineService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Synchronous features:
 * <ul>
 *   <li>1 MS : guide-reputation (user-reputation-service), guide-availability (guide-service)</li>
 *   <li>2 MS : submit, booking-readiness (guide-service + user-reputation-service)</li>
 * </ul>
 * Every remote call goes through {@link ResilientCaller} (CircuitBreaker + Retry + TimeLimiter).
 */
@Service
public class ExperienceIntegrationService {

    public static final String GUIDE_SERVICE = "guide-service";
    public static final String REPUTATION_SERVICE = "user-reputation-service";
    private static final double MIN_RATING = 3.0;

    private final ExperienceRepository experienceRepository;
    private final GuideClient guideClient;
    private final ReputationClient reputationClient;
    private final ExperienceEventPublisher publisher;
    private final ResilientCaller caller;
    private final ExperienceService experienceService;
    private final ExperienceTimelineService timeline;
    private final TransactionTemplate tx;

    public ExperienceIntegrationService(ExperienceRepository experienceRepository,
                                        GuideClient guideClient,
                                        ReputationClient reputationClient,
                                        ExperienceEventPublisher publisher,
                                        ResilientCaller caller,
                                        ExperienceService experienceService,
                                        ExperienceTimelineService timeline,
                                        TransactionTemplate tx) {
        this.experienceRepository = experienceRepository;
        this.guideClient = guideClient;
        this.reputationClient = reputationClient;
        this.publisher = publisher;
        this.caller = caller;
        this.experienceService = experienceService;
        this.timeline = timeline;
        this.tx = tx;
    }

    private <T> T call(String service, Supplier<T> action) {
        return caller.call(service, action);
    }

    private ExperienceSummary summary(Experience e) {
        return new ExperienceSummary(e.getId(), e.getGuideId(), e.getTitle(), e.getCity(), e.getStatus());
    }

    /**
     * user-reputation-service answers 404 ("User not found") until the guide has a profile there,
     * e.g. a guide who just signed up. For submit and booking readiness such a guide is treated like
     * a guide without reviews (allowed), instead of blocking every submission with a 404.
     * 503 / circuit breaker answers are still propagated.
     */
    private ReputationDto reputationOrNewGuide(UUID guideId) {
        try {
            return call(REPUTATION_SERVICE, () -> reputationClient.getReputation(guideId));
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return new ReputationDto(guideId, 0, 0, java.util.Map.of());
            }
            throw ex;
        }
    }

    private boolean reputationOk(ReputationDto r) {
        return r.totalReviews() == 0 || r.averageRating() >= MIN_RATING;
    }

    public GuideReputationView guideReputation(UUID id) {
        Experience e = experienceService.findVisible(id);
        ReputationDto rep = call(REPUTATION_SERVICE, () -> reputationClient.getReputation(e.getGuideId()));
        return new GuideReputationView(summary(e), rep);
    }

    /**
     * Asks guide-service about the calendar of the guide who owns the experience. That guide has none until
     * an admin approved them or they opened their availability page: a clear 409 instead of a misleading 404.
     */
    private <T> T callGuide(Supplier<T> action) {
        try {
            return call(GUIDE_SERVICE, action);
        } catch (ResponseStatusException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Le guide n'a pas encore de calendrier. Il est cree a l'ouverture de sa page de disponibilites.");
            }
            throw ex;
        }
    }

    public GuideAvailabilityView guideAvailability(UUID id, LocalDateTime start, LocalDateTime end) {
        checkRange(start, end);
        Experience e = experienceService.findVisible(id);
        AvailabilityDto dto = callGuide(
                () -> guideClient.checkAvailability(e.getGuideId(), start.toString(), end.toString()));
        return new GuideAvailabilityView(summary(e), start, end, dto.available());
    }

    /**
     * Owner (or admin) only. guide-service checks that the guide of the experience has a calendar.
     * The remote calls are made BEFORE the transaction, so no database connection waits for the network.
     */
    public SubmissionResult submit(UUID id) {
        Experience e = experienceService.findManageable(id);
        // Same rule as the web app (Submit button on DRAFT only): a rejected experience is first
        // corrected with PUT, which puts it back to DRAFT and clears the rejection reason.
        if (e.getStatus() != ExperienceStatus.DRAFT) {
            String hint = e.getStatus() == ExperienceStatus.REJECTED
                    ? " Modifiez-la d'abord : elle repassera en brouillon." : "";
            throw notADraft(e.getStatus(), hint);
        }
        callGuide(() -> guideClient.getGuide(e.getGuideId()));
        ReputationDto rep = reputationOrNewGuide(e.getGuideId());
        if (!reputationOk(rep)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Reputation du guide insuffisante (note moyenne " + rep.averageRating() + ").");
        }
        return tx.execute(status -> markSubmitted(id));
    }

    /**
     * One transaction: status, history and outbox event are committed together or not at all. Otherwise a
     * failure in between would leave an experience PENDING_REVIEW that no event ever sends to moderation.
     */
    private SubmissionResult markSubmitted(UUID id) {
        boolean submitted = experienceRepository.markSubmitted(id) == 1;
        Experience saved = experienceRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Experience introuvable."));
        if (!submitted) {
            // submitted, edited or deleted by another request during the remote calls
            throw notADraft(saved.getStatus(), "");
        }
        timeline.record(saved, ExperienceStatus.DRAFT, "Soumission a la moderation");
        publisher.publishSubmitted(saved);
        return new SubmissionResult(saved.getId(), saved.getStatus(), "Experience soumise a la moderation.");
    }

    private static ResponseStatusException notADraft(ExperienceStatus current, String hint) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Seule une experience en brouillon peut etre soumise (statut actuel : " + current + ")." + hint);
    }

    public BookingReadiness bookingReadiness(UUID id, LocalDateTime start, LocalDateTime end) {
        checkRange(start, end);
        Experience e = experienceService.findVisible(id);
        AvailabilityDto availability = callGuide(
                () -> guideClient.checkAvailability(e.getGuideId(), start.toString(), end.toString()));
        ReputationDto rep = reputationOrNewGuide(e.getGuideId());
        boolean repOk = reputationOk(rep);
        boolean published = e.getStatus() == ExperienceStatus.PUBLISHED;
        boolean bookable = availability.available() && repOk && published;
        String reason = bookable ? "Reservable"
                : !published ? "Experience non publiee"
                : !availability.available() ? "Guide indisponible sur ce creneau"
                : "Reputation du guide insuffisante";
        return new BookingReadiness(summary(e), availability.available(),
                rep.averageRating(), rep.totalReviews(), bookable, reason);
    }

    private static void checkRange(LocalDateTime start, LocalDateTime end) {
        if (start != null && end != null && !end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La date de fin doit etre apres la date de debut.");
        }
    }

}
