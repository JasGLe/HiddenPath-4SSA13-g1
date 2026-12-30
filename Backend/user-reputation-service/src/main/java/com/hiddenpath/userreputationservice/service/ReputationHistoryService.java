package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.ReputationPointResponse;
import com.hiddenpath.userreputationservice.entity.ReputationPoint;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReputationPointRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** One point each time a guide's average rating or trust level changes. */
@Service
@RequiredArgsConstructor
@Transactional
public class ReputationHistoryService {

    private final ReputationPointRepository points;
    private final UserRepository users;

    /** Called after each recompute; adds nothing when the rating and the level are still the same. */
    public void record(UUID guideId, long totalReviews, double average, TrustLevel level) {
        Double rating = totalReviews == 0 ? null : Math.round(average * 100.0) / 100.0;
        Optional<ReputationPoint> last = points.findFirstByGuideIdOrderByRecordedAtDesc(guideId);
        boolean unchanged = last
                .map(p -> Objects.equals(p.getAverageRating(), rating) && p.getTrustLevel() == level)
                .orElse(rating == null && level == TrustLevel.NEWCOMER); // a new guide: nothing to show yet
        if (!unchanged) {
            points.save(ReputationPoint.builder().guideId(guideId).averageRating(rating)
                    .totalReviews(totalReviews).trustLevel(level).recordedAt(Instant.now()).build());
        }
    }

    /** Oldest first, the 200 latest points at most; for the guide and admins only. */
    @Transactional(readOnly = true)
    public List<ReputationPointResponse> history(UUID userId, Jwt jwt, boolean admin) {
        User guide = users.findByAnyId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        if (!admin && !jwt.getSubject().equals(guide.getKeycloakId())) {
            throw new AccessDeniedException("You can only see your own reputation history");
        }
        return points.findTop200ByGuideIdOrderByRecordedAtDesc(guide.getId()).stream()
                .sorted(Comparator.comparing(ReputationPoint::getRecordedAt))
                .map(ReputationPointResponse::from).toList();
    }
}
