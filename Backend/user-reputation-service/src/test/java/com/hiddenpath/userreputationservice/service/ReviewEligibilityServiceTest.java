package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.BookingClient;
import com.hiddenpath.userreputationservice.client.ExperienceClient;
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
    @Mock BookingClient bookingClient;
    @Mock ExperienceClient experienceClient;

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
        when(bookingClient.getByUser(me.getId())).thenReturn(List.of(older, newer,
                booking(me.getId(), e2, "COMPLETED", today.minusDays(5))));
        when(experienceClient.getById(e1)).thenReturn(experience(e1, "PUBLISHED"));
        when(experienceClient.getById(e2)).thenReturn(experience(e2, "PUBLISHED"));

        List<ReviewableExperienceResponse> res = service.reviewableFor(null);

        assertThat(res).extracting(ReviewableExperienceResponse::experienceId).containsExactly(e1, e2);
        assertThat(res.get(0).bookingId()).isEqualTo(newer.id()); // deduplicated, most recent booking kept
        verify(experienceClient, times(1)).getById(e1);
    }

    @Test
    void reviewable_excludesReviewedAndNonCompleted() {
        UUID reviewed = UUID.randomUUID(), cancelled = UUID.randomUUID(), pending = UUID.randomUUID();
        when(bookingClient.getByUser(me.getId())).thenReturn(List.of(
                booking(me.getId(), reviewed, "COMPLETED", today),
                booking(me.getId(), cancelled, "CANCELLED", today),
                booking(me.getId(), pending, "PENDING", today)));
        when(reviewRepository.existsByAuthorIdAndExperienceId(me.getId(), reviewed)).thenReturn(true);

        assertThat(service.reviewableFor(null)).isEmpty();
        verifyNoInteractions(experienceClient);
    }

    @Test
    void reviewable_skipsUnpublishedAndRemoved() {
        UUID draft = UUID.randomUUID(), removed = UUID.randomUUID();
        when(bookingClient.getByUser(me.getId())).thenReturn(List.of(
                booking(me.getId(), draft, "COMPLETED", today),
                booking(me.getId(), removed, "COMPLETED", today)));
        when(experienceClient.getById(draft)).thenReturn(experience(draft, "DRAFT"));
        when(experienceClient.getById(removed)).thenThrow(notFound(removed));

        assertThat(service.reviewableFor(null)).isEmpty();
    }

    @Test
    void reviewable_inactiveUser() {
        me.setStatus(UserStatus.SUSPENDED);

        assertThatThrownBy(() -> service.reviewableFor(null)).isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(bookingClient, experienceClient);
    }

    @Test
    void reviewable_bookingServiceDown() {
        when(bookingClient.getByUser(me.getId())).thenThrow(serviceDown(me.getId()));

        assertThatThrownBy(() -> service.reviewableFor(null)).isInstanceOf(RetryableException.class);
    }
}
