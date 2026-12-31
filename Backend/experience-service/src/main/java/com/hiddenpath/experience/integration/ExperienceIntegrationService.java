package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.dto.ExperienceResponse;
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
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Synchronous features:
 * <ul>
 *   <li>1 MS : guide-reputation (user-reputation-service), guide-availability,
 *       guide-profiles, guide-profile (guide-service)</li>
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

    /** Profiles registered in guide-service, so that the guide picks one instead of typing an id. */
    public List<GuideProfileOption> guideProfiles() {
        return call(GUIDE_SERVICE, guideClient::listGuides).stream()
                .map(g -> new GuideProfileOption(g.id(),
                        g.profil() == null || g.profil().isBlank() ? "Profil sans description" : g.profil().trim()))
                .sorted(Comparator.comparing(GuideProfileOption::label, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(GuideProfileOption::id))
                .toList();
    }

    /** Owner or admin. The profile must exist in guide-service; the remote call is made before the transaction. */
    public ExperienceResponse linkGuideProfile(UUID id, Long guideProfileId) {
        experienceService.findManageable(id);
        if (guideProfileId != null) {
            call(GUIDE_SERVICE, () -> guideClient.getGuide(guideProfileId));
        }
        return experienceService.linkGuideProfile(id, guideProfileId);
    }

    /**
     * The profile connected by the guide always wins: a caller must not test the calendar of somebody else.
     * The parameter is only used when nothing is connected (existing API clients).
     */
    private static Long profileOf(Experience e, Long requested) {
        Long profile = e.getGuideProfileId() != null ? e.getGuideProfileId() : requested;
        if (profile == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Le guide n'a pas encore relie son calendrier a cette experience.");
        }
        return profile;
    }

    public GuideAvailabilityView guideAvailability(UUID id, Long requestedProfileId,
                                                   LocalDateTime start, LocalDateTime end) {
        checkRange(start, end);
        Experience e = experienceService.findVisible(id);
        Long guideProfileId = profileOf(e, requestedProfileId);
        AvailabilityDto dto = call(GUIDE_SERVICE,
                () -> guideClient.checkAvailability(guideProfileId, start.toString(), end.toString()));
        return new GuideAvailabilityView(summary(e), guideProfileId, start, end, dto.available());
    }

    /**
     * Owner (or admin) only. The guide profile checked in guide-service is the calendar connected to the
     * experience; the parameter is only used when nothing is connected (API clients).
     * The remote calls are made BEFORE the transaction, so no database connection waits for the network.
     */
    public SubmissionResult submit(UUID id, Long requestedProfileId) {
        Experience e = experienceService.findManageable(id);
        // Same rule as the web app (Submit button on DRAFT only): a rejected experience is first
        // corrected with PUT, which puts it back to DRAFT and clears the rejection reason.
        if (e.getStatus() != ExperienceStatus.DRAFT) {
            String hint = e.getStatus() == ExperienceStatus.REJECTED
                    ? " Modifiez-la d'abord : elle repassera en brouillon." : "";
            throw notADraft(e.getStatus(), hint);
        }
        boolean connected = e.getGuideProfileId() != null;
        Long guideProfileId = connected ? e.getGuideProfileId() : requestedProfileId;
        if (guideProfileId != null) {
            requireGuideProfile(guideProfileId, connected);
        }
        ReputationDto rep = reputationOrNewGuide(e.getGuideId());
        if (!reputationOk(rep)) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Reputation du guide insuffisante (note moyenne " + rep.averageRating() + ").");
        }
        return tx.execute(status -> markSubmitted(id, guideProfileId));
    }

    /** A connected profile that was deleted in guide-service gives a clear 409 instead of a misleading 404. */
    private void requireGuideProfile(Long guideProfileId, boolean connected) {
        try {
            call(GUIDE_SERVICE, () -> guideClient.getGuide(guideProfileId));
        } catch (ResponseStatusException ex) {
            if (connected && ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Le profil de guide relie a cette experience n'existe plus. Reliez de nouveau votre calendrier.");
            }
            throw ex;
        }
    }

    /**
     * One transaction: status, history and outbox event are committed together or not at all. Otherwise a
     * failure in between would leave an experience PENDING_REVIEW that no event ever sends to moderation.
     */
    private SubmissionResult markSubmitted(UUID id, Long guideProfileId) {
        boolean submitted = experienceRepository.markSubmitted(id) == 1;
        Experience saved = experienceRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Experience introuvable."));
        if (!submitted) {
            // submitted, edited or deleted by another request during the remote calls
            throw notADraft(saved.getStatus(), "");
        }
        timeline.record(saved, ExperienceStatus.DRAFT, "Soumission a la moderation");
        publisher.publishSubmitted(saved, guideProfileId);
        return new SubmissionResult(saved.getId(), saved.getStatus(), "Experience soumise a la moderation.");
    }

    private static ResponseStatusException notADraft(ExperienceStatus current, String hint) {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Seule une experience en brouillon peut etre soumise (statut actuel : " + current + ")." + hint);
    }

    public BookingReadiness bookingReadiness(UUID id, Long requestedProfileId,
                                             LocalDateTime start, LocalDateTime end) {
        checkRange(start, end);
        Experience e = experienceService.findVisible(id);
        Long guideProfileId = profileOf(e, requestedProfileId);
        AvailabilityDto availability = call(GUIDE_SERVICE,
                () -> guideClient.checkAvailability(guideProfileId, start.toString(), end.toString()));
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
