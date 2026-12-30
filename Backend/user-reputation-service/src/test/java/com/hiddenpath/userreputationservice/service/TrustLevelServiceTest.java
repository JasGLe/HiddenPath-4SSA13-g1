package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.events.projection.ExperienceReadModel;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.service.FeignTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TrustLevelServiceTest {

    @Mock UserRepository userRepository;
    @Mock ReviewRepository reviewRepository;
    @Mock ExperienceReadModel experienceReadModel;
    @Mock ReputationHistoryService history;
    @Mock GuideBadgeService guideBadges;
    @Mock ApplicationEventPublisher events;

    @InjectMocks TrustLevelService trustLevelService;

    UUID guideId = UUID.randomUUID();
    User guide;

    @BeforeEach
    void setUp() {
        guide = User.builder().id(guideId).email("g@h.p").firstName("G").lastName("H").build();
    }

    private void stats(long total, double avg) {
        ReviewRepository.ReputationStats s = mock(ReviewRepository.ReputationStats.class);
        when(s.getTotal()).thenReturn(total);
        lenient().when(s.getAverage()).thenReturn(avg);
        when(reviewRepository.computeStats(guideId)).thenReturn(s);
    }

    @Test
    void recompute_success_silver() {
        UUID e1 = UUID.randomUUID(), e2 = UUID.randomUUID(), e3 = UUID.randomUUID(), e4 = UUID.randomUUID();
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide));
        stats(15, 3.6);
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of(e1, e2, e3, e4));
        when(experienceReadModel.find(e1)).thenReturn(Optional.of(experience(e1, "PUBLISHED")));
        when(experienceReadModel.find(e2)).thenReturn(Optional.of(experience(e2, "PUBLISHED")));
        when(experienceReadModel.find(e3)).thenReturn(Optional.of(experience(e3, "DRAFT")));
        when(experienceReadModel.find(e4)).thenReturn(Optional.empty()); // removed -> counts as not published
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse res = trustLevelService.recompute(guideId);

        assertThat(res.trustLevel()).isEqualTo(TrustLevel.SILVER);
        assertThat(guide.getTrustLevel()).isEqualTo(TrustLevel.SILVER);
    }

    @Test
    void recompute_levelChanged_raisesEvent() {
        UUID e1 = UUID.randomUUID(), e2 = UUID.randomUUID();
        guide.setTrustLevel(TrustLevel.BRONZE);
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide));
        stats(12, 3.8);
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of(e1, e2));
        when(experienceReadModel.find(e1)).thenReturn(Optional.of(experience(e1, "PUBLISHED")));
        when(experienceReadModel.find(e2)).thenReturn(Optional.of(experience(e2, "PUBLISHED")));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        trustLevelService.recompute(guideId);

        ArgumentCaptor<TrustLevelChangedEvent> captor = ArgumentCaptor.forClass(TrustLevelChangedEvent.class);
        verify(events).publishEvent(captor.capture());
        TrustLevelChangedEvent e = captor.getValue();
        assertThat(e.previousLevel()).isEqualTo(TrustLevel.BRONZE);
        assertThat(e.newLevel()).isEqualTo(TrustLevel.SILVER);
        assertThat(e.direction()).isEqualTo("UPGRADE");
        assertThat(e.totalReviews()).isEqualTo(12);
        assertThat(e.averageRating()).isEqualTo(3.8);
        assertThat(e.publishedExperiences()).isEqualTo(2);
        verify(history).record(guideId, 12, 3.8, TrustLevel.SILVER);
        verify(guideBadges).awardNewBadges(guide);
    }

    @Test
    void recompute_sameLevel_noEvent() {
        guide.setTrustLevel(TrustLevel.BRONZE);
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide));
        stats(4, 3.2);
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(trustLevelService.recompute(guideId).trustLevel()).isEqualTo(TrustLevel.BRONZE);
        verifyNoInteractions(events);
    }

    @Test
    void recompute_byKeycloakId_usesOurIdForReviewsAndEvent() {
        UUID keycloakId = UUID.randomUUID();
        when(userRepository.findByAnyId(keycloakId)).thenReturn(Optional.of(guide));
        stats(4, 3.2);   // stubbed for our id only
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        trustLevelService.recompute(keycloakId);

        ArgumentCaptor<TrustLevelChangedEvent> captor = ArgumentCaptor.forClass(TrustLevelChangedEvent.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().guideId()).isEqualTo(guideId);
    }

    @Test
    void recompute_userNotFound() {
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> trustLevelService.recompute(guideId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void recompute_inactiveUser() {
        guide.setStatus(UserStatus.SUSPENDED);
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide));

        assertThatThrownBy(() -> trustLevelService.recompute(guideId))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(experienceReadModel);
    }

    @Test
    void recompute_tooFewReviewsLeft_backToNewcomer() {
        guide.setTrustLevel(TrustLevel.BRONZE);
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide));
        stats(0, 0);
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(trustLevelService.recompute(guideId).trustLevel()).isEqualTo(TrustLevel.NEWCOMER);

        ArgumentCaptor<TrustLevelChangedEvent> captor = ArgumentCaptor.forClass(TrustLevelChangedEvent.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().direction()).isEqualTo("DOWNGRADE");
        assertThat(captor.getValue().totalReviews()).isZero();
    }

    @Test
    void recompute_serviceDown() {
        UUID e1 = UUID.randomUUID();
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide));
        stats(5, 4.0);
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of(e1));
        when(experienceReadModel.find(e1)).thenThrow(serviceDown(e1));

        assertThatThrownBy(() -> trustLevelService.recompute(guideId))
                .isInstanceOf(RetryableException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void compute_thresholds() {
        assertThat(TrustLevel.compute(3, 2.9, 5)).isEqualTo(TrustLevel.NEWCOMER);
        assertThat(TrustLevel.compute(3, 3.0, 0)).isEqualTo(TrustLevel.BRONZE);
        assertThat(TrustLevel.compute(30, 4.2, 1)).isEqualTo(TrustLevel.SILVER);
        assertThat(TrustLevel.compute(30, 4.2, 2)).isEqualTo(TrustLevel.GOLD);
        assertThat(TrustLevel.compute(60, 4.8, 3)).isEqualTo(TrustLevel.PLATINUM);
    }
}
