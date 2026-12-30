package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.GuideBadgesResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.GuideBadge;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshotRepository;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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

    public GuideBadgesResponse badges(UUID userId) {
        User guide = userRepository.findByAnyId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        ReviewRepository.ReputationStats stats = reviewRepository.computeStats(guide.getId());
        long total = stats.getTotal() == null ? 0 : stats.getTotal();
        double average = stats.getAverage() == null ? 0 : stats.getAverage();
        long completed = bookings.countCompletedForGuide(guide.knownIds());
        return new GuideBadgesResponse(guide.getId(), completed, GuideBadge.earned(total, average, completed));
    }
}
