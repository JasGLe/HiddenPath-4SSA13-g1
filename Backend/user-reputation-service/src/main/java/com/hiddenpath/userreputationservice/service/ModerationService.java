package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.entity.Report;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.ReportStatus;
import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.repository.ReportRepository;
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

/**
 * F7: automatic moderation. When an admin confirms (RESOLVES) a report against a user,
 * the confirmed reports against that user in the moderation window are counted; at the
 * threshold an ACTIVE user is suspended and a UserStatusChangedEvent is raised.
 */
@Slf4j
@Service
@Transactional
public class ModerationService {

    private final ReportRepository reportRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher events;
    private final long threshold;
    private final int windowDays;
    private final Clock clock;

    @Autowired
    public ModerationService(ReportRepository reportRepository,
                             UserRepository userRepository,
                             ApplicationEventPublisher events,
                             @Value("${reputation.moderation.auto-suspend-threshold:3}") long threshold,
                             @Value("${reputation.moderation.window-days:90}") int windowDays) {
        this(reportRepository, userRepository, events, threshold, windowDays, Clock.systemUTC());
    }

    ModerationService(ReportRepository reportRepository, UserRepository userRepository,
                      ApplicationEventPublisher events, long threshold, int windowDays, Clock clock) {
        this.reportRepository = reportRepository;
        this.userRepository = userRepository;
        this.events = events;
        this.threshold = threshold;
        this.windowDays = windowDays;
        this.clock = clock;
    }

    /** Called when a report has just moved to RESOLVED. */
    public void onReportConfirmed(Report report) {
        if (report.getTargetType() != ReportTargetType.USER || report.getStatus() != ReportStatus.RESOLVED) {
            return;
        }
        User user = userRepository.findById(report.getTargetId()).orElse(null);
        if (user == null || user.getStatus() != UserStatus.ACTIVE) {
            return; // never touches an already suspended/banned account
        }

        Instant since = Instant.now(clock).minus(Duration.ofDays(windowDays));
        long confirmed = reportRepository.countByTargetTypeAndTargetIdAndStatusAndResolvedAtAfter(
                ReportTargetType.USER, user.getId(), ReportStatus.RESOLVED, since);
        if (confirmed < threshold) {
            log.info("User {} has {} confirmed report(s), threshold {}", user.getId(), confirmed, threshold);
            return;
        }

        user.setStatus(UserStatus.SUSPENDED);
        userRepository.save(user);
        log.warn("User {} auto-suspended after {} confirmed reports in {} days", user.getId(), confirmed, windowDays);
        events.publishEvent(new UserStatusChangedEvent(user.getId(), UserStatus.ACTIVE, UserStatus.SUSPENDED,
                StatusChangeTrigger.AUTO_REPORT_THRESHOLD, confirmed));
    }
}
