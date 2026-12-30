package com.hiddenpath.userreputationservice.service;

import com.hiddenpath.userreputationservice.dto.GuideBadgesResponse;
import com.hiddenpath.userreputationservice.entity.Review;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.GuideBadge;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshot;
import com.hiddenpath.userreputationservice.events.projection.BookingSnapshotRepository;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshot;
import com.hiddenpath.userreputationservice.events.projection.ExperienceSnapshotRepository;
import com.hiddenpath.userreputationservice.exception.ResourceNotFoundException;
import com.hiddenpath.userreputationservice.messaging.event.GuideBadgeEarnedEvent;
import com.hiddenpath.userreputationservice.repository.GuideBadgeAwardRepository;
import com.hiddenpath.userreputationservice.repository.ReviewRepository;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationEventPublisher;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Badges against a real PostgreSQL: which reviews and bookings count, and the exact thresholds. */
@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class GuideBadgeServiceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired UserRepository users;
    @Autowired ReviewRepository reviews;
    @Autowired BookingSnapshotRepository bookings;
    @Autowired ExperienceSnapshotRepository experiences;

    @Autowired GuideBadgeAwardRepository awards;

    ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    GuideBadgeService service;
    User guide, traveler;

    @BeforeEach
    void setUp() {
        service = new GuideBadgeService(users, reviews, bookings, experiences, awards, events);
        guide = users.save(user("guide"));
        traveler = users.save(user("traveler"));
    }

    @Test
    void newGuide_hasNoBadge() {
        GuideBadgesResponse r = service.badges(guide.getId());
        assertThat(r.badges()).isEmpty();
        assertThat(r.completedBookings()).isZero();
    }

    @Test
    void topRated_needsTenVisibleReviewsAndAnAverageOf4_5() {
        for (int i = 0; i < 9; i++) review(i < 5 ? 4 : 5);
        assertThat(service.badges(guide.getId()).badges()).as("9 reviews").isEmpty();

        Review tenth = review(5);
        assertThat(service.badges(guide.getId()).badges()).as("10 reviews, 4.5").containsExactly(GuideBadge.TOP_RATED);

        tenth.setHiddenAt(Instant.now());
        reviews.save(tenth);
        assertThat(service.badges(guide.getId()).badges()).as("one hidden by a moderator").isEmpty();

        review(4);
        assertThat(service.badges(guide.getId()).badges()).as("10 reviews, 4.4").isEmpty();
    }

    @Test
    void tenCompleted_countsBothIdsOfTheGuide_andOnlyCompletedBookings() {
        UUID withOurId = experience(guide.getId());
        UUID withKeycloakId = experience(UUID.fromString(guide.getKeycloakId()));
        UUID someoneElses = experience(UUID.randomUUID());
        for (int i = 0; i < 9; i++) booking(i < 4 ? withOurId : withKeycloakId, "COMPLETED");
        booking(withOurId, "CONFIRMED");
        booking(withOurId, "CANCELLED");
        booking(someoneElses, "COMPLETED");
        assertThat(service.badges(guide.getId()).completedBookings()).isEqualTo(9);
        assertThat(service.badges(guide.getId()).badges()).isEmpty();

        booking(withKeycloakId, "COMPLETED");
        GuideBadgesResponse r = service.badges(UUID.fromString(guide.getKeycloakId()));
        assertThat(r.guideId()).isEqualTo(guide.getId());
        assertThat(r.badges()).containsExactly(GuideBadge.TEN_EXPERIENCES_COMPLETED);
    }

    @Test
    void badgeEarned_isAnnouncedOnce_evenWhenLostAndEarnedAgain() {
        for (int i = 0; i < 9; i++) review(5);
        service.awardNewBadges(guide);
        verifyNoInteractions(events);

        Review tenth = review(5);
        service.awardNewBadges(guide);
        service.awardNewBadges(guide);
        reviews.delete(tenth);
        service.awardNewBadges(guide);
        review(5);
        service.awardNewBadges(guide);

        verify(events, times(1)).publishEvent(new GuideBadgeEarnedEvent(guide.getId(), GuideBadge.TOP_RATED));
        verifyNoMoreInteractions(events);
    }

    @Test
    void tenthCompletedBooking_announcesTheBadge_exceptWhileSuspended() {
        UUID experienceId = experience(UUID.fromString(guide.getKeycloakId()));
        for (int i = 0; i < 10; i++) booking(experienceId, "COMPLETED");
        guide.setStatus(UserStatus.SUSPENDED);
        service.awardNewBadgesForExperience(experienceId);
        service.awardNewBadgesForExperience(UUID.randomUUID()); // unknown experience
        verifyNoInteractions(events);

        guide.setStatus(UserStatus.ACTIVE);
        service.awardNewBadgesForExperience(experienceId);
        verify(events).publishEvent(new GuideBadgeEarnedEvent(guide.getId(), GuideBadge.TEN_EXPERIENCES_COMPLETED));
    }

    @Test
    void unknownUser_isNotFound() {
        assertThatThrownBy(() -> service.badges(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }

    private Review review(int rating) {
        return reviews.save(Review.builder().author(traveler).experienceId(UUID.randomUUID())
                .guideId(guide.getId()).rating(rating).build());
    }

    private UUID experience(UUID guideId) {
        UUID id = UUID.randomUUID();
        experiences.save(ExperienceSnapshot.builder().experienceId(id).guideId(guideId).status("PUBLISHED")
                .lastEventAt(Instant.now()).build());
        return id;
    }

    private void booking(UUID experienceId, String status) {
        bookings.save(BookingSnapshot.builder().bookingId(UUID.randomUUID()).userId(traveler.getId())
                .experienceId(experienceId).status(status).lastEventAt(Instant.now()).build());
    }

    private static User user(String name) {
        return User.builder().keycloakId(UUID.randomUUID().toString()).email(name + "@example.com")
                .firstName(name).lastName("X").build();
    }
}
