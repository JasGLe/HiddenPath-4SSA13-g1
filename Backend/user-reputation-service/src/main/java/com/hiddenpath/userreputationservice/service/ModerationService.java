package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.entity.Report;
import com.hiddenpath.userreputationservice.entity.Review;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.ReportStatus;
import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.messaging.event.ReviewChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.repository.ReportRepository;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * F7: automatic moderation. When an admin confirms (RESOLVES) a report against a user,
 * the different reporters with a confirmed report against that user in the moderation
 * window are counted (one person alone can never get someone suspended); at the threshold
 * an ACTIVE user is suspended and a UserStatusChangedEvent is raised.
 * A confirmed report against a review hides that review at once.
 */
@Slf4j
@Service
@Transactional
public class ModerationService {

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final ReviewRepository reviewRepository;
    private final ApplicationEventPublisher events;
    private final long threshold;
    private final int windowDays;
    private final Clock clock;

    @Autowired
    public ModerationService(ReportRepository reportRepository,
                             UserRepository userRepository,
                             ReviewRepository reviewRepository,
                             ApplicationEventPublisher events,
                             @Value("${reputation.moderation.auto-suspend-threshold:3}") long threshold,
                             @Value("${reputation.moderation.window-days:90}") int windowDays) {
        this(reportRepository, userRepository, reviewRepository, events, threshold, windowDays, Clock.systemUTC());
    }

    ModerationService(ReportRepository reportRepository, UserRepository userRepository,
                      ReviewRepository reviewRepository, ApplicationEventPublisher events,
                      long threshold, int windowDays, Clock clock) {
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
        this.reviewRepository = reviewRepository;
        this.events = events;
        this.threshold = threshold;
        this.windowDays = windowDays;
        this.clock = clock;
    }

    /** Called when a report has just moved to RESOLVED. */
    public void onReportConfirmed(Report report) {
        if (report.getStatus() != ReportStatus.RESOLVED) {
            return;
        }
        if (report.getTargetType() == ReportTargetType.REVIEW) {
            setHidden(report.getTargetId(), true);
        } else {
            suspendAtThreshold(report);
        }
    }

    /**
     * Called when a RESOLVED report has just moved to another status (confirmed by mistake): the review is
     * shown again, unless another confirmed report keeps it hidden. A suspension is never lifted here.
     */
    public void onConfirmationWithdrawn(Report report) {
        if (report.getTargetType() == ReportTargetType.REVIEW
                && !reportRepository.existsByTargetTypeAndTargetIdAndStatus(
                        ReportTargetType.REVIEW, report.getTargetId(), ReportStatus.RESOLVED)) {
            setHidden(report.getTargetId(), false);
        }
    }

    private void setHidden(UUID reviewId, boolean hidden) {
        Review review = reviewRepository.findById(reviewId).orElse(null);
        if (review == null || review.isHidden() == hidden) {
            return; // deleted in the meantime, or nothing to change
        }
        review.setHiddenAt(hidden ? Instant.now(clock) : null);
        reviewRepository.save(review);
        log.info("Review {} of guide {} {}", reviewId, review.getGuideId(), hidden ? "hidden" : "shown again");
        // through the outbox: the guide's trust level is recomputed without (or again with) this review
        events.publishEvent(ReviewChangedEvent.of(
                hidden ? ReviewChangedEvent.Change.HIDDEN : ReviewChangedEvent.Change.RESTORED, review));
    }

    private void suspendAtThreshold(Report report) {
        User user = userRepository.findById(report.getTargetId()).orElse(null);
        if (user == null || user.getStatus() != UserStatus.ACTIVE) {
            return; // never touches an already suspended/banned account
        }

        Instant since = Instant.now(clock).minus(Duration.ofDays(windowDays));
        long reporters = reportRepository.countReportersWithConfirmedReport(user.getId(), since);
        if (reporters < threshold) {
            log.info("User {} has confirmed reports from {} reporter(s), threshold {}", user.getId(), reporters, threshold);
            return;
        }

        user.setStatus(UserStatus.SUSPENDED);
        userRepository.save(user);
        log.warn("User {} auto-suspended after confirmed reports from {} reporters in {} days", user.getId(), reporters, windowDays);
        events.publishEvent(new UserStatusChangedEvent(user.getId(), UserStatus.ACTIVE, UserStatus.SUSPENDED,
                StatusChangeTrigger.AUTO_REPORT_THRESHOLD, reporters));
    }
}
