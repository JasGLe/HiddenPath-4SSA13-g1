package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.GuideBadgesResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.GuideBadge;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshotRepository;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshot;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshotRepository;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.messaging.event.GuideBadgeEarnedEvent;
import com.hiddenpath.userreputationservice.repository.GuideBadgeAwardRepository;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Badges of a guide, computed on demand from the visible reviews and from the local snapshots fed by
 * booking.* and experience.* events. No call to another service: bookings completed before those
 * events existed are not counted.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GuideBadgeService {

    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final BookingSnapshotRepository bookings;
    private final ExperienceSnapshotRepository experiences;
    private final GuideBadgeAwardRepository awards;
    private final ApplicationEventPublisher events;

    public GuideBadgesResponse badges(UUID userId) {
        User guide = userRepository.findByAnyId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        return badges(guide);
    }

    /** Notifies the guide of each badge earned for the first time. Called when the guide's reviews change. */
    @Transactional
    public void awardNewBadges(User guide) {
        if (guide.getStatus() != UserStatus.ACTIVE) {
            return; // awarded at the next change once the account is active again
        }
        for (GuideBadge badge : badges(guide).badges()) {
            if (awards.award(guide.getId(), badge.name(), Instant.now()) == 1) {
                events.publishEvent(new GuideBadgeEarnedEvent(guide.getId(), badge));
            }
        }
    }

    /** Same, for the guide of an experience whose booking was completed (unknown experience or guide: nothing). */
    @Transactional
    public void awardNewBadgesForExperience(UUID experienceId) {
        experiences.findById(experienceId).map(ExperienceSnapshot::getGuideId)
                .flatMap(userRepository::findByAnyId)
                .ifPresent(this::awardNewBadges);
    }

    private GuideBadgesResponse badges(User guide) {
        ReviewRepository.ReputationStats stats = reviewRepository.computeStats(guide.getId());
        long total = stats.getTotal() == null ? 0 : stats.getTotal();
        double average = stats.getAverage() == null ? 0 : stats.getAverage();
        long completed = bookings.countCompletedForGuide(guide.knownIds());
        return new GuideBadgesResponse(guide.getId(), completed, GuideBadge.earned(total, average, completed));
    }
}
