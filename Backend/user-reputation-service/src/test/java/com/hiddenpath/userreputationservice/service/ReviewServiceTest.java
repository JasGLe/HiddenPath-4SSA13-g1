package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.client.ExperienceClient;
import com.hiddenpath.userreputationservice.client.ParticipationVerifier;
import com.hiddenpath.userreputationservice.client.dto.ExperienceDto;
import com.hiddenpath.userreputationservice.dto.ReviewCreateRequest;
import com.hiddenpath.userreputationservice.dto.ReviewResponse;
import com.hiddenpath.userreputationservice.entity.Review;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.exception.BadRequestException;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.hiddenpath.userreputationservice.messaging.event.ReviewChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.service.FeignTestSupport.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock ReviewRepository reviewRepository;
    @Mock UserRepository userRepository;
    @Mock UserService userService;
    @Mock ParticipationVerifier participationVerifier;
    @Mock ExperienceClient experienceClient;
    @Mock ApplicationEventPublisher events;

    @InjectMocks ReviewService reviewService;

    UUID experienceId = UUID.randomUUID();
    UUID guideId = UUID.randomUUID();
    User author;
    ReviewCreateRequest req;

    @BeforeEach
    void setUp() {
        author = User.builder().id(UUID.randomUUID()).email("a@b.c").firstName("A").lastName("B").build();
        req = new ReviewCreateRequest(experienceId, 5, "Great", 4, null, 5);
        when(userService.requireCurrentUser(any())).thenReturn(author);
    }

    @Test
    void create_success() {
        when(experienceClient.getById(experienceId)).thenReturn(publishedBy(guideId));
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide()));
        when(participationVerifier.hasParticipated(author.getId(), experienceId)).thenReturn(true);
        when(reviewRepository.save(any(Review.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewResponse res = reviewService.create(null, req);

        assertThat(res.experienceId()).isEqualTo(experienceId);
        assertThat(res.guideId()).as("guide of the experience").isEqualTo(guideId);
        assertThat(res.communicationRating()).isEqualTo(4);
        assertThat(res.safetyRating()).isNull();
        assertThat(res.authenticityRating()).isEqualTo(5);
        verify(reviewRepository).save(any(Review.class));
    }

    @Test
    void create_raisesReviewCreatedEvent() {
        when(experienceClient.getById(experienceId)).thenReturn(publishedBy(guideId));
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide()));
        when(participationVerifier.hasParticipated(author.getId(), experienceId)).thenReturn(true);
        when(reviewRepository.save(any(Review.class))).thenAnswer(inv -> inv.getArgument(0));

        reviewService.create(null, req);

        ArgumentCaptor<ReviewCreatedEvent> captor = ArgumentCaptor.forClass(ReviewCreatedEvent.class);
        verify(events).publishEvent(captor.capture());
        ReviewCreatedEvent e = captor.getValue();
        assertThat(e.guideId()).isEqualTo(guideId);
        assertThat(e.authorId()).isEqualTo(author.getId());
        assertThat(e.experienceId()).isEqualTo(experienceId);
        assertThat(e.rating()).isEqualTo(5);
        assertThat(e.comment()).isEqualTo("Great");
    }

    @Test
    void create_rejected_noEvent() {
        when(experienceClient.getById(experienceId)).thenReturn(experience(experienceId, "DRAFT"));

        assertThatThrownBy(() -> reviewService.create(null, req)).isInstanceOf(ConflictException.class);
        verifyNoInteractions(events);
    }

    @Test
    void create_experienceNotFound() {
        when(experienceClient.getById(experienceId)).thenThrow(notFound(experienceId));

        assertThatThrownBy(() -> reviewService.create(null, req))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(experienceId.toString());
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void create_experienceNotPublished() {
        when(experienceClient.getById(experienceId)).thenReturn(experience(experienceId, "DRAFT"));

        assertThatThrownBy(() -> reviewService.create(null, req))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Experience is not published and cannot be reviewed");
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void create_withoutCompletedBooking_isRefused() {
        when(experienceClient.getById(experienceId)).thenReturn(publishedBy(guideId));
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.of(guide()));
        when(participationVerifier.hasParticipated(author.getId(), experienceId)).thenReturn(false);

        assertThatThrownBy(() -> reviewService.create(null, req)).isInstanceOf(AccessDeniedException.class);
        verify(reviewRepository, never()).save(any());
        verifyNoInteractions(events);
    }

    @Test
    void create_ownExperience_isRefused() {
        UUID authorKeycloakId = UUID.randomUUID();
        when(experienceClient.getById(experienceId)).thenReturn(publishedBy(authorKeycloakId));
        when(userRepository.findByAnyId(authorKeycloakId)).thenReturn(Optional.of(author));

        assertThatThrownBy(() -> reviewService.create(null, req)).isInstanceOf(BadRequestException.class);
        verify(reviewRepository, never()).save(any());
    }

    @Test
    void create_experienceWithKeycloakGuideId_storesOurId() {
        UUID keycloakId = UUID.randomUUID();
        when(experienceClient.getById(experienceId)).thenReturn(publishedBy(keycloakId));
        when(userRepository.findByAnyId(keycloakId)).thenReturn(Optional.of(guide()));
        when(participationVerifier.hasParticipated(author.getId(), experienceId)).thenReturn(true);
        when(reviewRepository.save(any(Review.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThat(reviewService.create(null, req).guideId()).isEqualTo(guideId);
    }

    @Test
    void create_unknownOrMissingGuide_isNotFound() {
        when(experienceClient.getById(experienceId)).thenReturn(publishedBy(guideId), publishedBy(null));
        when(userRepository.findByAnyId(guideId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> reviewService.create(null, req)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> reviewService.create(null, req)).isInstanceOf(ResourceNotFoundException.class);
        verify(reviewRepository, never()).save(any());
    }

    private Review review(User by) {
        Review review = Review.builder().id(UUID.randomUUID()).author(by).experienceId(experienceId)
                .guideId(guideId).rating(1).build();
        when(reviewRepository.findById(review.getId())).thenReturn(Optional.of(review));
        return review;
    }

    @Test
    void delete_ownReview_raisesReviewDeleted() {
        Review review = review(author);

        reviewService.delete(review.getId(), null, false);

        verify(reviewRepository).delete(review);
        verify(events).publishEvent(new ReviewChangedEvent(ReviewChangedEvent.Change.DELETED, review.getId(),
                experienceId, guideId, author.getId()));
    }

    @Test
    void delete_someoneElsesReview_isRefused() {
        Review review = review(guide());

        assertThatThrownBy(() -> reviewService.delete(review.getId(), null, false))
                .isInstanceOf(AccessDeniedException.class);
        verify(reviewRepository, never()).delete(any(Review.class));
        verifyNoInteractions(events);
    }

    @Test
    void delete_ownHiddenReview_isRefused() {
        Review review = review(author);
        review.setHiddenAt(java.time.Instant.now());

        assertThatThrownBy(() -> reviewService.delete(review.getId(), null, false))
                .isInstanceOf(ConflictException.class);
        verify(reviewRepository, never()).delete(any(Review.class));
        verifyNoInteractions(events);
    }

    private User guide() {
        return User.builder().id(guideId).email("g@h.p").firstName("G").lastName("H").build();
    }

    private ExperienceDto publishedBy(UUID guide) {
        return new ExperienceDto(experienceId, guide, "Hidden tour", "desc", BigDecimal.TEN, 90, 10,
                "Tunis", "PUBLISHED", UUID.randomUUID());
    }
}
