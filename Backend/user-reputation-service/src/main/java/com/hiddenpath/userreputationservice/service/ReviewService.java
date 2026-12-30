package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.ExperienceClient;
import com.hiddenpath.userreputationservice.client.ParticipationVerifier;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.dto.ReputationResponse;
import com.hiddenpath.userreputationservice.dto.ReviewCreateRequest;
import com.hiddenpath.userreputationservice.dto.ReviewResponse;
import com.hiddenpath.userreputationservice.entity.Review;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import com.hiddenpath.userreputationservice.messaging.event.ReviewChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewRepliedEvent;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.TreeMap;
import java.util.Optional;
import java.util.UUID;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final UserRepository userRepository;
    private final UserService userService;
    private final ParticipationVerifier participationVerifier;
    private final ExperienceClient experienceClient;
    private final ApplicationEventPublisher events;

    public ReviewResponse create(Jwt jwt, ReviewCreateRequest req) {
        User author = userService.requireCurrentUser(jwt);

        if (author.getStatus() != UserStatus.ACTIVE) {
            throw new AccessDeniedException("Your account cannot publish reviews");
        }
        // the experience holds the guide's Keycloak id, the review keeps our own user id
        UUID experienceGuideId = requirePublishedExperience(req.experienceId()).guideId();
        UUID guideId = Optional.ofNullable(experienceGuideId).flatMap(userRepository::findByAnyId).map(User::getId)
                .orElseThrow(() -> new ResourceNotFoundException("Guide not found: " + experienceGuideId));
        if (author.getId().equals(guideId)) {
            throw new BadRequestException("You cannot review yourself");
        }
        if (reviewRepository.existsByAuthorIdAndExperienceId(author.getId(), req.experienceId())) {
            throw new ConflictException("You already reviewed this experience");
        }
        if (!participationVerifier.hasParticipated(author.getId(), req.experienceId())) {
            throw new AccessDeniedException("Only participants can review this experience");
        }

        Review review = Review.builder()
                .author(author)
                .experienceId(req.experienceId())
                .guideId(guideId)
                .rating(req.rating())
                .comment(req.comment())
                .communicationRating(req.communicationRating())
                .safetyRating(req.safetyRating())
                .authenticityRating(req.authenticityRating())
                .build();
        Review saved = reviewRepository.save(review);
        // F5: sent to RabbitMQ after commit (guide notification + async trust-level recompute)
        events.publishEvent(new ReviewCreatedEvent(saved.getId(), saved.getExperienceId(),
                saved.getGuideId(), author.getId(), saved.getRating(), saved.getComment()));
        return ReviewResponse.from(saved);
    }

    /**
     * Synchronous call to experience-service (via Eureka + OpenFeign):
     * the experience must exist and be PUBLISHED to accept a review. Its guideId is the reviewed guide.
     */
    private ExperienceDto requirePublishedExperience(UUID experienceId) {
        ExperienceDto experience;
        try {
            experience = experienceClient.getById(experienceId);
        } catch (FeignException.NotFound e) {
            throw new ResourceNotFoundException("Experience " + experienceId + " not found");
        }
        if (experience == null || !experience.isPublished()) {
            throw new ConflictException("Experience is not published and cannot be reviewed");
        }
        return experience;
    }

    /**
     * Hidden reviews are left out unless includeHidden is asked by an admin, or by the author for
     * their own list (authorId = the caller); for anyone else the flag is ignored.
     */
    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> search(UUID experienceId, UUID guideId, UUID authorId, boolean includeHidden,
                                               Jwt jwt, boolean admin, Pageable pageable) {
        Specification<Review> spec = (root, query, cb) -> cb.conjunction();
        if (!includeHidden || !(admin || isCaller(jwt, authorId))) {
            spec = spec.and((root, query, cb) -> cb.isNull(root.get("hiddenAt")));
        }
        if (experienceId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("experienceId"), experienceId));
        }
        if (guideId != null) {
            UUID ownId = userRepository.findByAnyId(guideId).map(User::getId).orElse(guideId);
            spec = spec.and((root, query, cb) -> cb.equal(root.get("guideId"), ownId));
        }
        if (authorId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("author").get("id"), authorId));
        }
        return PageResponse.from(reviewRepository.findAll(spec, pageable).map(ReviewResponse::from));
    }

    private boolean isCaller(Jwt jwt, UUID userId) {
        return userId != null && userRepository.findByKeycloakId(jwt.getSubject())
                .map(User::getId).filter(userId::equals).isPresent();
    }

    /** One public reply per review, by the reviewed guide; replying again replaces the text, without a new notification. */
    public ReviewResponse reply(UUID id, Jwt jwt, String text) {
        Review review = find(id);
        if (!isCaller(jwt, review.getGuideId())) {
            throw new AccessDeniedException("Only the reviewed guide can reply to this review");
        }
        if (review.isHidden()) {
            throw new ConflictException("This review was hidden by a moderator");
        }
        boolean firstReply = review.getGuideReply() == null;
        review.setGuideReply(text.strip());
        review.setGuideRepliedAt(Instant.now());
        Review saved = reviewRepository.save(review);
        if (firstReply) {
            events.publishEvent(new ReviewRepliedEvent(saved.getId(), saved.getExperienceId(),
                    saved.getAuthor().getId(), saved.getGuideReply()));
        }
        return ReviewResponse.from(saved);
    }

    /** By the guide who wrote it, or by an admin. */
    public void deleteReply(UUID id, Jwt jwt, boolean admin) {
        Review review = find(id);
        if (!admin && !isCaller(jwt, review.getGuideId())) {
            throw new AccessDeniedException("You can only delete your own replies");
        }
        review.setGuideReply(null);
        review.setGuideRepliedAt(null);
        reviewRepository.save(review);
    }

    private Review find(UUID id) {
        return reviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + id));
    }

    public void delete(UUID id, Jwt jwt, boolean admin) {
        Review review = find(id);
        if (!admin) {
            User me = userService.requireCurrentUser(jwt);
            if (!review.getAuthor().getId().equals(me.getId())) {
                throw new AccessDeniedException("You can only delete your own reviews");
            }
            if (review.isHidden()) { // otherwise the author could delete it and post it again
                throw new ConflictException("This review was hidden by a moderator and cannot be deleted");
            }
        }
        reviewRepository.delete(review);
        events.publishEvent(ReviewChangedEvent.of(ReviewChangedEvent.Change.DELETED, review));
    }

    @Transactional(readOnly = true)
    public ReputationResponse reputation(UUID userId) {
        UUID guideId = userRepository.findByAnyId(userId).map(User::getId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        ReviewRepository.ReputationStats stats = reviewRepository.computeStats(guideId);
        long total = stats.getTotal() == null ? 0 : stats.getTotal();
        double average = (total == 0 || stats.getAverage() == null) ? 0 : round(stats.getAverage());

        Map<Integer, Long> distribution = new TreeMap<>();
        for (int i = 1; i <= 5; i++) distribution.put(i, 0L);
        reviewRepository.countByRating(guideId)
                .forEach(rc -> distribution.put(rc.getRating(), rc.getTotal()));

        return new ReputationResponse(guideId, average, total, distribution, new ReputationResponse.DetailedRatings(
                round(stats.getCommunication()), round(stats.getSafety()), round(stats.getAuthenticity())));
    }

    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 100.0) / 100.0;
    }
}