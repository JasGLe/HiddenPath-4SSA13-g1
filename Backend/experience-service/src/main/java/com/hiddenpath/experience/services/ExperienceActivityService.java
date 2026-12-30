package com.hiddenpath.experience.services;

import com.hiddenpath.experience.entities.Experience;
import com.hiddenpath.experience.repositories.ExperienceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Business counters of an experience maintained from events (eventual consistency). Every method runs in
 * the transaction of ReliableEventProcessor, together with the processed_events row: a redelivered event
 * is never counted twice.
 */
@Service
public class ExperienceActivityService {

    public static final int MIN_RATING = 1;
    public static final int MAX_RATING = 5;
    private static final Logger log = LoggerFactory.getLogger(ExperienceActivityService.class);

    private final ExperienceRepository experiences;

    public ExperienceActivityService(ExperienceRepository experiences) {
        this.experiences = experiences;
    }

    /** Incremental average: avg' = (avg * n + rating) / (n + 1), rounded to 2 decimals. */
    public boolean recordReview(UUID experienceId, int rating) {
        return experiences.findById(experienceId).map(e -> {
            int count = valueOf(e.getReviewCount());
            double average = e.getAverageRating() == null ? 0 : e.getAverageRating();
            double next = (average * count + rating) / (count + 1);
            e.setAverageRating(BigDecimal.valueOf(next).setScale(2, RoundingMode.HALF_UP).doubleValue());
            e.setReviewCount(count + 1);
            experiences.save(e);
            log.info("Avis {}/5 sur {} : moyenne {} ({} avis)", rating, experienceId, e.getAverageRating(), count + 1);
            return true;
        }).orElseGet(() -> unknown(experienceId));
    }

    public boolean bookingConfirmed(UUID experienceId) {
        return update(experienceId, e -> e.setConfirmedBookings(valueOf(e.getConfirmedBookings()) + 1));
    }

    /** Only the cancellation of a CONFIRMED booking frees a place (a PENDING one was never counted). */
    public boolean bookingCancelled(UUID experienceId, boolean wasConfirmed) {
        if (!wasConfirmed) {
            return false;
        }
        return update(experienceId, e -> e.setConfirmedBookings(Math.max(0, valueOf(e.getConfirmedBookings()) - 1)));
    }

    /** A completed booking leaves the confirmed ones. */
    public boolean bookingCompleted(UUID experienceId) {
        return update(experienceId, e -> {
            e.setConfirmedBookings(Math.max(0, valueOf(e.getConfirmedBookings()) - 1));
            e.setCompletedBookings(valueOf(e.getCompletedBookings()) + 1);
        });
    }

    private boolean update(UUID experienceId, Consumer<Experience> change) {
        return experiences.findById(experienceId).map(e -> {
            change.accept(e);
            experiences.save(e);
            return true;
        }).orElseGet(() -> unknown(experienceId));
    }

    private static boolean unknown(UUID experienceId) {
        log.warn("Evenement ignore : experience {} inconnue", experienceId);
        return false;
    }

    public static int valueOf(Integer counter) {
        return counter == null ? 0 : counter;
    }
}
