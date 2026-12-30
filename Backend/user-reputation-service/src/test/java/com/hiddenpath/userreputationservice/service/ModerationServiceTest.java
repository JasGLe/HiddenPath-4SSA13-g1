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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ModerationServiceTest {

    @Mock ReportRepository reportRepository;
    @Mock UserRepository userRepository;
    @Mock ReviewRepository reviewRepository;
    @Mock ApplicationEventPublisher events;

    Instant now = Instant.parse("2026-12-09T10:00:00Z");
    ModerationService service;
    User user;
    Report report;

    @BeforeEach
    void setUp() {
        service = new ModerationService(reportRepository, userRepository, reviewRepository, events, 3, 90,
                Clock.fixed(now, ZoneOffset.UTC));
        user = User.builder().id(UUID.randomUUID()).email("u@h.p").firstName("U").lastName("S").build();
        report = Report.builder().id(UUID.randomUUID()).targetType(ReportTargetType.USER)
                .targetId(user.getId()).reason("scam").status(ReportStatus.RESOLVED).build();
    }

    private void confirmedReports(long n) {
        when(reportRepository.countByTargetTypeAndTargetIdAndStatusAndResolvedAtAfter(
                ReportTargetType.USER, user.getId(), ReportStatus.RESOLVED, now.minusSeconds(90L * 24 * 3600)))
                .thenReturn(n);
    }

    @Test
    void thirdConfirmedReport_suspends() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        confirmedReports(3);

        service.onReportConfirmed(report);

        assertThat(user.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        verify(userRepository).save(user);
        ArgumentCaptor<UserStatusChangedEvent> captor = ArgumentCaptor.forClass(UserStatusChangedEvent.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().trigger()).isEqualTo(StatusChangeTrigger.AUTO_REPORT_THRESHOLD);
        assertThat(captor.getValue().confirmedReports()).isEqualTo(3L);
        assertThat(captor.getValue().newStatus()).isEqualTo(UserStatus.SUSPENDED);
    }

    @Test
    void belowThreshold_noChange() {
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        confirmedReports(2);

        service.onReportConfirmed(report);

        assertThat(user.getStatus()).isEqualTo(UserStatus.ACTIVE);
        verify(userRepository, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void alreadyBanned_noChange() {
        user.setStatus(UserStatus.BANNED);
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));

        service.onReportConfirmed(report);

        assertThat(user.getStatus()).isEqualTo(UserStatus.BANNED);
        verifyNoInteractions(reportRepository, events);
    }

    @Test
    void confirmedReviewReport_hidesTheReview() {
        Review review = reportedReview();

        service.onReportConfirmed(report);
        service.onReportConfirmed(report); // a second report on the same review: nothing more to do

        assertThat(review.getHiddenAt()).isEqualTo(now);
        verify(events, times(1)).publishEvent(ReviewChangedEvent.of(ReviewChangedEvent.Change.HIDDEN, review));
        verifyNoMoreInteractions(events);
        verifyNoInteractions(userRepository);
    }

    @Test
    void confirmedReportOnDeletedReview_ignored() {
        report.setTargetType(ReportTargetType.REVIEW);
        when(reviewRepository.findById(report.getTargetId())).thenReturn(Optional.empty());

        service.onReportConfirmed(report);

        verifyNoInteractions(userRepository, reportRepository, events);
    }

    @Test
    void confirmationWithdrawn_showsTheReviewAgain() {
        Review review = reportedReview();
        review.setHiddenAt(now);
        report.setStatus(ReportStatus.REJECTED);

        service.onConfirmationWithdrawn(report);

        assertThat(review.isHidden()).isFalse();
        verify(events).publishEvent(ReviewChangedEvent.of(ReviewChangedEvent.Change.RESTORED, review));
    }

    @Test
    void confirmationWithdrawn_otherConfirmedReport_staysHidden() {
        report.setTargetType(ReportTargetType.REVIEW);
        report.setStatus(ReportStatus.REJECTED);
        when(reportRepository.existsByTargetTypeAndTargetIdAndStatus(
                ReportTargetType.REVIEW, report.getTargetId(), ReportStatus.RESOLVED)).thenReturn(true);

        service.onConfirmationWithdrawn(report);

        verifyNoInteractions(reviewRepository, events);
    }

    private Review reportedReview() {
        Review review = Review.builder().id(UUID.randomUUID()).author(user).experienceId(UUID.randomUUID())
                .guideId(UUID.randomUUID()).rating(1).build();
        report.setTargetType(ReportTargetType.REVIEW);
        report.setTargetId(review.getId());
        when(reviewRepository.findById(review.getId())).thenReturn(Optional.of(review));
        return review;
    }

    @Test
    void rejectedReport_ignored() {
        report.setStatus(ReportStatus.REJECTED);

        service.onReportConfirmed(report);

        verifyNoInteractions(userRepository, reportRepository, events);
    }
}
