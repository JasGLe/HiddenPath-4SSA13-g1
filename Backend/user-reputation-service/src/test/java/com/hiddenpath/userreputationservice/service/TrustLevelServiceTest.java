package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.ExperienceClient;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
    @Mock ExperienceClient experienceClient;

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
        when(userRepository.findById(guideId)).thenReturn(Optional.of(guide));
        stats(15, 3.6);
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of(e1, e2, e3, e4));
        when(experienceClient.getById(e1)).thenReturn(experience(e1, "PUBLISHED"));
        when(experienceClient.getById(e2)).thenReturn(experience(e2, "PUBLISHED"));
        when(experienceClient.getById(e3)).thenReturn(experience(e3, "DRAFT"));
        when(experienceClient.getById(e4)).thenThrow(notFound(e4)); // removed -> counts as not published
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse res = trustLevelService.recompute(guideId);

        assertThat(res.trustLevel()).isEqualTo(TrustLevel.SILVER);
        assertThat(guide.getTrustLevel()).isEqualTo(TrustLevel.SILVER);
    }

    @Test
    void recompute_userNotFound() {
        when(userRepository.findById(guideId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> trustLevelService.recompute(guideId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void recompute_inactiveUser() {
        guide.setStatus(UserStatus.SUSPENDED);
        when(userRepository.findById(guideId)).thenReturn(Optional.of(guide));

        assertThatThrownBy(() -> trustLevelService.recompute(guideId))
                .isInstanceOf(ConflictException.class);
        verifyNoInteractions(experienceClient);
    }

    @Test
    void recompute_tooFewReviews() {
        when(userRepository.findById(guideId)).thenReturn(Optional.of(guide));
        stats(2, 5.0);

        assertThatThrownBy(() -> trustLevelService.recompute(guideId))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(experienceClient);
    }

    @Test
    void recompute_serviceDown() {
        UUID e1 = UUID.randomUUID();
        when(userRepository.findById(guideId)).thenReturn(Optional.of(guide));
        stats(5, 4.0);
        when(reviewRepository.findDistinctExperienceIdsByGuideId(guideId)).thenReturn(List.of(e1));
        when(experienceClient.getById(e1)).thenThrow(serviceDown(e1));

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
