package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.ReportUpdateRequest;
import com.hiddenpath.userreputationservice.entity.Report;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.ReportStatus;
import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;
import com.hiddenpath.userreputationservice.messaging.event.ReportDecidedEvent;
import com.hiddenpath.userreputationservice.repository.ReportRepository;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock ReportRepository reportRepository;
    @Mock ReviewRepository reviewRepository;
    @Mock UserRepository userRepository;
    @Mock UserService userService;
    @Mock ModerationService moderationService;
    @Mock ApplicationEventPublisher events;
    @InjectMocks ReportService reportService;

    Report report;

    @BeforeEach
    void setUp() {
        User reporter = User.builder().id(UUID.randomUUID()).email("r@h.p").firstName("R").lastName("P").build();
        report = Report.builder().id(UUID.randomUUID()).reporter(reporter).targetType(ReportTargetType.USER)
                .targetId(UUID.randomUUID()).reason("scam").build();
        when(reportRepository.findById(report.getId())).thenReturn(Optional.of(report));
    }

    @Test
    void resolving_triggersModeration() {
        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.RESOLVED, "confirmed"));

        assertThat(report.getResolvedAt()).isNotNull();
        verify(moderationService).onReportConfirmed(report);
    }

    @Test
    void alreadyResolved_orRejected_noModeration() {
        report.setStatus(ReportStatus.RESOLVED);
        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.RESOLVED, "again"));
        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.REJECTED, null));

        verify(moderationService, never()).onReportConfirmed(any());
        verify(moderationService).onConfirmationWithdrawn(report);
    }

    @Test
    void reporterIsToldOncePerDecision() {
        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.IN_REVIEW, null));
        verifyNoInteractions(events);

        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.RESOLVED, null));
        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.RESOLVED, "note added later"));
        verify(events, times(1)).publishEvent(decided(true));

        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.REJECTED, "confirmed by mistake"));
        verify(events).publishEvent(decided(false));
        verifyNoMoreInteractions(events);
    }

    private ReportDecidedEvent decided(boolean confirmed) {
        return new ReportDecidedEvent(report.getId(), report.getReporter().getId(), ReportTargetType.USER, confirmed);
    }
}
