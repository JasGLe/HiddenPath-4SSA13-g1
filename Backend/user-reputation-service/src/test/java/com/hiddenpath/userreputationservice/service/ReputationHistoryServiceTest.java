package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.entity.ReputationPoint;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.repository.ReputationPointRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReputationHistoryServiceTest {

    @Mock ReputationPointRepository points;
    @Mock UserRepository users;
    @InjectMocks ReputationHistoryService service;

    UUID guideId = UUID.randomUUID();

    private ReputationPoint point(Double average, TrustLevel level, long at) {
        return ReputationPoint.builder().guideId(guideId).averageRating(average).totalReviews(4).trustLevel(level)
                .recordedAt(Instant.ofEpochSecond(at)).build();
    }

    private void last(ReputationPoint p) {
        when(points.findFirstByGuideIdOrderByRecordedAtDesc(guideId)).thenReturn(Optional.ofNullable(p));
    }

    @Test
    void sameRatingAndLevel_addsNothing_evenWithMoreReviews() {
        last(point(4.33, TrustLevel.BRONZE, 1));
        service.record(guideId, 9, 4.333333, TrustLevel.BRONZE);
        verify(points, never()).save(any());
    }

    @Test
    void ratingOrLevelChange_addsAPoint() {
        last(point(4.33, TrustLevel.BRONZE, 1));
        service.record(guideId, 5, 4.4, TrustLevel.BRONZE);
        service.record(guideId, 5, 4.33, TrustLevel.SILVER);
        verify(points, times(2)).save(any());
    }

    @Test
    void newGuideWithoutReviews_hasNoPoint_butLosingTheLastReviewIsOne() {
        last(null);
        service.record(guideId, 0, 0, TrustLevel.NEWCOMER);
        verify(points, never()).save(any());

        last(point(5.0, TrustLevel.NEWCOMER, 1));
        service.record(guideId, 0, 0, TrustLevel.NEWCOMER);
        ArgumentCaptor<ReputationPoint> saved = ArgumentCaptor.forClass(ReputationPoint.class);
        verify(points).save(saved.capture());
        assertThat(saved.getValue().getAverageRating()).isNull();
    }

    @Test
    void history_isOldestFirst_forTheGuideAndAdminsOnly() {
        User guide = User.builder().id(guideId).keycloakId("kc-g").build();
        when(users.findByAnyId(guideId)).thenReturn(Optional.of(guide));
        when(points.findTop200ByGuideIdOrderByRecordedAtDesc(guideId))
                .thenReturn(List.of(point(4.0, TrustLevel.BRONZE, 2), point(5.0, TrustLevel.NEWCOMER, 1)));

        assertThat(service.history(guideId, GuideApplicationServiceTest.jwt("kc-g", "guide"), false))
                .extracting("averageRating").containsExactly(5.0, 4.0);
        assertThat(service.history(guideId, GuideApplicationServiceTest.jwt("kc-admin", "admin"), true)).hasSize(2);
        assertThatThrownBy(() -> service.history(guideId, GuideApplicationServiceTest.jwt("kc-other", "guide"), false))
                .isInstanceOf(AccessDeniedException.class);
    }
}
