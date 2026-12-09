package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.ExperienceClient;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Recomputes a guide's trust level from local review stats and from the number of
 * reviewed experiences that are still PUBLISHED in experience-service (OpenFeign).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TrustLevelService {

    static final long MIN_REVIEWS = 3;

    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ExperienceClient experienceClient;
    private final ApplicationEventPublisher events;

    @Transactional
    public UserResponse recompute(UUID guideId) {
        User guide = userRepository.findById(guideId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + guideId));

        if (guide.getStatus() != UserStatus.ACTIVE) {
            throw new ConflictException("Cannot compute trust level for inactive guide");
        }

        ReviewRepository.ReputationStats stats = reviewRepository.computeStats(guideId);
        long total = stats == null || stats.getTotal() == null ? 0 : stats.getTotal();
        if (total < MIN_REVIEWS) {
            throw new BadRequestException("Need at least " + MIN_REVIEWS + " reviews to compute a trust level");
        }
        double average = stats.getAverage() == null ? 0 : stats.getAverage();

        long published = countPublishedExperiences(reviewRepository.findDistinctExperienceIdsByGuideId(guideId));

        TrustLevel level = TrustLevel.compute(total, average, published);
        log.info("Trust level for guide {}: {} (reviews={}, avg={}, publishedExperiences={})",
                guideId, level, total, average, published);

        TrustLevel previous = guide.getTrustLevel() == null ? TrustLevel.NEWCOMER : guide.getTrustLevel();
        guide.setTrustLevel(level);
        UserResponse response = UserResponse.from(userRepository.save(guide));
        if (level != previous) {
            // F6: guide notified after commit
            events.publishEvent(new TrustLevelChangedEvent(guideId, previous, level, total,
                    Math.round(average * 100.0) / 100.0, published));
        }
        return response;
    }

    /**
     * One Feign call per reviewed experience. A removed experience (404) just counts as
     * not published; any other remote failure propagates (mapped to 503 by the handler).
     */
    private long countPublishedExperiences(List<UUID> experienceIds) {
        long published = 0;
        for (UUID id : experienceIds) {
            try {
                ExperienceDto experience = experienceClient.getById(id);
                if (experience != null && experience.isPublished()) {
                    published++;
                }
            } catch (FeignException.NotFound e) {
                log.debug("Experience {} no longer exists in experience-service", id);
            }
        }
        return published;
    }
}
