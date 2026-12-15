package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.events.projection.BookingReadModel;
import com.hiddenpath.userreputationservice.events.projection.ExperienceReadModel;
import com.hiddenpath.userreputationservice.client.dto.BookingDto;
import com.hiddenpath.userreputationservice.dto.ReviewableExperienceResponse;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import feign.RetryableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.service.FeignTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewEligibilityServiceTest {

    @Mock UserService userService;
    @Mock ReviewRepository reviewRepository;
    @Mock BookingReadModel bookingReadModel;
    @Mock ExperienceReadModel experienceReadModel;

    @InjectMocks ReviewEligibilityService service;

    User me;
    LocalDate today = LocalDate.of(2026, 12, 1);

    @BeforeEach
    void setUp() {
        me = User.builder().id(UUID.randomUUID()).email("t@h.p").firstName("T").lastName("R").build();
        when(userService.requireCurrentUser(any())).thenReturn(me);
    }

    @Test
    void reviewable_success() {
        UUID e1 = UUID.randomUUID(), e2 = UUID.randomUUID();
        BookingDto older = booking(me.getId(), e1, "COMPLETED", today.minusDays(30));
        BookingDto newer = booking(me.getId(), e1, "COMPLETED", today);
        when(bookingReadModel.bookingsOf(me.getId())).thenReturn(List.of(older, newer,
                booking(me.getId(), e2, "COMPLETED", today.minusDays(5))));
        when(experienceReadModel.find(e1)).thenReturn(Optional.of(experience(e1, "PUBLISHED")));
        when(experienceReadModel.find(e2)).thenReturn(Optional.of(experience(e2, "PUBLISHED")));

        List<ReviewableExperienceResponse> res = service.reviewableFor(null);

        assertThat(res).extracting(ReviewableExperienceResponse::experienceId).containsExactly(e1, e2);
        assertThat(res.get(0).bookingId()).isEqualTo(newer.id()); // deduplicated, most recent booking kept
        verify(experienceReadModel, times(1)).find(e1);
    }

    @Test
    void reviewable_excludesReviewedAndNonCompleted() {
        UUID reviewed = UUID.randomUUID(), cancelled = UUID.randomUUID(), pending = UUID.randomUUID();
        when(bookingReadModel.bookingsOf(me.getId())).thenReturn(List.of(
                booking(me.getId(), reviewed, "COMPLETED", today),
                booking(me.getId(), cancelled, "CANCELLED", today),
                booking(me.getId(), pending, "PENDING", today)));
        when(reviewRepository.existsByAuthorIdAndExperienceId(me.getId(), reviewed)).thenReturn(true);

        assertThat(service.reviewableFor(null)).isEmpty();
        verifyNoInteractions(experienceReadModel);
    }

    @Test
    void reviewable_skipsUnpublishedAndRemoved() {
        UUID draft = UUID.randomUUID(), removed = UUID.randomUUID();
        when(bookingReadModel.bookingsOf(me.getId())).thenReturn(List.of(
                booking(me.getId(), draft, "COMPLETED", today),
                booking(me.getId(), removed, "COMPLETED", today)));
        when(experienceReadModel.find(draft)).thenReturn(Optional.of(experience(draft, "DRAFT")));
        when(experienceReadModel.find(removed)).thenReturn(Optional.empty());

        assertThat(service.reviewableFor(null)).isEmpty();
    }

    @Test
    void reviewable_inactiveUser() {
        me.setStatus(UserStatus.SUSPENDED);

        assertThatThrownBy(() -> service.reviewableFor(null)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(bookingReadModel, experienceReadModel);
    }

    @Test
    void reviewable_bookingServiceDown() {
        when(bookingReadModel.bookingsOf(me.getId())).thenThrow(serviceDown(me.getId()));

        assertThatThrownBy(() -> service.reviewableFor(null)).isInstanceOf(RetryableException.class);
    }
}
