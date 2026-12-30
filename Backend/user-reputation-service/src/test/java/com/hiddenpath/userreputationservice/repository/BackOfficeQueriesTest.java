package com.hiddenpath.userreputationservice.repository;

import com.hiddenpath.userreputationservice.dto.PageResponse;
import com.hiddenpath.userreputationservice.dto.ReportResponse;
import com.hiddenpath.userreputationservice.dto.ReportUpdateRequest;
import com.hiddenpath.userreputationservice.dto.ReviewResponse;
import com.hiddenpath.userreputationservice.dto.UserResponse;
import com.hiddenpath.userreputationservice.entity.Report;
import com.hiddenpath.userreputationservice.entity.Review;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.ReportStatus;
import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.exception.ConflictException;
import com.hiddenpath.userreputationservice.messaging.event.ReviewRepliedEvent;
import com.hiddenpath.userreputationservice.service.ModerationService;
import com.hiddenpath.userreputationservice.service.ReportService;
import com.hiddenpath.userreputationservice.service.ReviewService;
import com.hiddenpath.userreputationservice.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/** Filters used by the Angular back office: admin user list, reviews by author, reports by target. */
@DataJpaTest
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BackOfficeQueriesTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:16-alpine");

    @Autowired UserRepository userRepository;
    @Autowired ReviewRepository reviewRepository;
    @Autowired ReportRepository reportRepository;

    ApplicationEventPublisher events;
    UserService userService;
    ReviewService reviewService;
    ReportService reportService;

    User amira, youssef, lucas;

    @BeforeEach
    void setUp() {
        events = mock(ApplicationEventPublisher.class);
        userService = new UserService(userRepository, events, null);
        reviewService = new ReviewService(reviewRepository, userRepository, userService, null, null, events);
        reportService = new ReportService(reportRepository, reviewRepository, userRepository, userService,
                new ModerationService(reportRepository, userRepository, reviewRepository, events, 3, 90), events);

        amira = userRepository.save(user("amira@example.com", "Amira", "Ben Salah", UserStatus.ACTIVE));
        youssef = userRepository.save(user("youssef@example.com", "Youssef", "Trabelsi", UserStatus.ACTIVE));
        lucas = userRepository.save(user("lucas@example.com", "Lucas", "Martin", UserStatus.SUSPENDED));
    }

    @Test
    void guideFoundByOwnIdAndByKeycloakId() {
        UUID keycloakId = UUID.randomUUID();
        amira.setKeycloakId(keycloakId.toString());
        userRepository.saveAndFlush(amira);
        reviewRepository.save(Review.builder().author(youssef).experienceId(UUID.randomUUID())
                .guideId(amira.getId()).rating(2).build());

        for (UUID id : new UUID[]{amira.getId(), keycloakId}) {
            assertThat(reviewService.reputation(id).guideId()).isEqualTo(amira.getId());
            assertThat(reviewService.reputation(id).averageRating()).isEqualTo(2.0);
            assertThat(reviewService.search(null, id, null, false, null, false, PageRequest.of(0, 20)).content()).hasSize(1);
            assertThat(userService.getProfile(id, null, true)).isEqualTo(UserResponse.from(amira));
        }
        assertThat(userRepository.findByAnyId(UUID.randomUUID())).isEmpty();
    }

    @Test
    void usersFilteredByStatusAndText() {
        PageResponse<UserResponse> suspended = userService.search(UserStatus.SUSPENDED, null, PageRequest.of(0, 20));
        assertThat(suspended.content()).extracting(UserResponse::email).containsExactly("lucas@example.com");

        PageResponse<UserResponse> byName = userService.search(null, "TRAB", PageRequest.of(0, 20));
        assertThat(byName.content()).extracting(UserResponse::email).containsExactly("youssef@example.com");

        PageResponse<UserResponse> byEmail = userService.search(UserStatus.ACTIVE, "amira@", PageRequest.of(0, 20));
        assertThat(byEmail.totalElements()).isEqualTo(1);

        assertThat(userService.search(null, "  ", PageRequest.of(0, 20)).totalElements()).isEqualTo(3);
    }

    @Test
    void reviewsFilteredByAuthor() {
        UUID guide = youssef.getId();
        reviewRepository.save(Review.builder().author(amira).experienceId(UUID.randomUUID()).guideId(guide).rating(5).build());
        reviewRepository.save(Review.builder().author(amira).experienceId(UUID.randomUUID()).guideId(guide).rating(4).build());
        reviewRepository.save(Review.builder().author(lucas).experienceId(UUID.randomUUID()).guideId(guide).rating(2).build());

        PageResponse<ReviewResponse> mine = reviewService.search(null, null, amira.getId(), false, null, false, PageRequest.of(0, 20));
        assertThat(mine.totalElements()).isEqualTo(2);
        assertThat(mine.content()).allMatch(r -> r.authorId().equals(amira.getId()));

        assertThat(reviewService.search(null, guide, null, false, null, false, PageRequest.of(0, 20)).totalElements()).isEqualTo(3);
    }

    @Test
    void reportsFilteredByTargetAndStatus() {
        reportRepository.save(report(youssef, lucas.getId(), ReportStatus.PENDING));
        reportRepository.save(report(amira, lucas.getId(), ReportStatus.RESOLVED));
        reportRepository.save(report(amira, youssef.getId(), ReportStatus.PENDING));

        PageResponse<ReportResponse> againstLucas =
                reportService.list(null, ReportTargetType.USER, lucas.getId(), PageRequest.of(0, 20));
        assertThat(againstLucas.totalElements()).isEqualTo(2);

        assertThat(reportService.list(ReportStatus.PENDING, null, null, PageRequest.of(0, 20)).totalElements())
                .isEqualTo(2);
        assertThat(reportService.list(ReportStatus.RESOLVED, null, lucas.getId(), PageRequest.of(0, 20)).totalElements())
                .isEqualTo(1);
    }

    /** Confirming a report hides the review everywhere except for its author and admins; undoing shows it again. */
    @Test
    void confirmedReport_hidesTheReview_andRejectingItAfterwardsRestoresIt() {
        UUID guide = youssef.getId();
        Review abusive = reviewRepository.save(Review.builder().author(amira).experienceId(UUID.randomUUID())
                .guideId(guide).rating(1).build());
        reviewRepository.save(Review.builder().author(lucas).experienceId(UUID.randomUUID()).guideId(guide).rating(5).build());
        Report report = report(youssef, abusive.getId(), ReportStatus.PENDING);
        report.setTargetType(ReportTargetType.REVIEW);
        reportRepository.save(report);

        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.RESOLVED, null));

        assertThat(visibleReviewsOf(guide, false, null, false)).isEqualTo(1);
        assertThat(visibleReviewsOf(guide, true, jwtOf(youssef), false)).as("flag ignored for others").isEqualTo(1);
        assertThat(visibleReviewsOf(guide, true, jwtOf(youssef), true)).as("admin").isEqualTo(2);
        assertThat(reviewService.search(null, null, amira.getId(), true, jwtOf(amira), false, PageRequest.of(0, 20))
                .content()).as("author's own list").singleElement().matches(ReviewResponse::hidden);
        assertThat(reviewService.search(null, null, amira.getId(), true, jwtOf(lucas), false, PageRequest.of(0, 20))
                .totalElements()).isZero();
        assertThat(reviewService.reputation(guide).averageRating()).isEqualTo(5.0);
        assertThat(reviewService.reputation(guide).totalReviews()).isEqualTo(1);
        assertThat(reviewService.reputation(guide).distribution()).containsEntry(1, 0L);
        assertThat(reviewRepository.findDistinctExperienceIdsByGuideId(guide)).hasSize(1);
        assertThat(reviewRepository.countByAuthorIdAndHiddenAtIsNull(amira.getId())).isZero();

        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.REJECTED, null));

        assertThat(visibleReviewsOf(guide, false, null, false)).isEqualTo(2);
        assertThat(reviewService.reputation(guide).averageRating()).isEqualTo(3.0);
    }

    @Test
    void autoSuspension_needsThreeDifferentReporters() {
        User target = userRepository.save(user("target@example.com", "Target", "User", UserStatus.ACTIVE));
        User sara = userRepository.save(user("sara@example.com", "Sara", "Gharbi", UserStatus.ACTIVE));

        for (User reporter : new User[]{amira, amira, amira, youssef}) {
            confirmReport(reporter, target);
        }
        assertThat(target.getStatus()).as("4 confirmed reports, 2 reporters").isEqualTo(UserStatus.ACTIVE);

        confirmReport(sara, target);
        assertThat(target.getStatus()).isEqualTo(UserStatus.SUSPENDED);
    }

    private void confirmReport(User reporter, User target) {
        Report report = reportRepository.save(report(reporter, target.getId(), ReportStatus.PENDING));
        reportService.update(report.getId(), new ReportUpdateRequest(ReportStatus.RESOLVED, null));
    }

    @Test
    void onlyTheReviewedGuideReplies_andGuideOrAdminDeletesTheReply() {
        UUID id = reviewRepository.save(Review.builder().author(amira).experienceId(UUID.randomUUID())
                .guideId(youssef.getId()).rating(4).build()).getId();

        for (User other : new User[]{amira, lucas}) {
            assertThatThrownBy(() -> reviewService.reply(id, jwtOf(other), "hi")).isInstanceOf(AccessDeniedException.class);
        }
        reviewService.reply(id, jwtOf(youssef), "Thanks");
        assertThat(reviewService.reply(id, jwtOf(youssef), "  Thank you! ").guideReply()).isEqualTo("Thank you!");
        verify(events, times(1)).publishEvent(any(ReviewRepliedEvent.class)); // editing the reply does not notify again
        assertThat(reviewService.search(null, youssef.getId(), null, false, null, false, PageRequest.of(0, 20)).content())
                .singleElement().satisfies(r -> {
                    assertThat(r.guideReply()).isEqualTo("Thank you!");
                    assertThat(r.guideRepliedAt()).isNotNull();
                });

        assertThatThrownBy(() -> reviewService.deleteReply(id, jwtOf(amira), false)).isInstanceOf(AccessDeniedException.class);
        reviewService.deleteReply(id, jwtOf(lucas), true);
        assertThat(reviewRepository.findById(id).orElseThrow().getGuideReply()).isNull();

        Review hidden = reviewRepository.findById(id).orElseThrow();
        hidden.setHiddenAt(java.time.Instant.now());
        assertThatThrownBy(() -> reviewService.reply(id, jwtOf(youssef), "x")).isInstanceOf(ConflictException.class);
    }

    @Test
    void detailedRatings_averageOnlyTheReviewsThatHaveThem() {
        UUID guide = youssef.getId();
        assertThat(reviewService.reputation(guide).details().safety()).isNull();
        for (Integer safety : new Integer[]{5, 4, 4, null}) {
            reviewRepository.save(Review.builder().author(amira).experienceId(UUID.randomUUID()).guideId(guide)
                    .rating(3).safetyRating(safety).build());
        }
        var details = reviewService.reputation(guide).details();
        assertThat(details.safety()).isEqualTo(4.33);
        assertThat(details.communication()).isNull();
        assertThat(reviewService.reputation(guide).averageRating()).isEqualTo(3.0);
    }

    private long visibleReviewsOf(UUID guide, boolean includeHidden, Jwt jwt, boolean admin) {
        return reviewService.search(null, guide, null, includeHidden, jwt, admin, PageRequest.of(0, 20)).totalElements();
    }

    private static Jwt jwtOf(User user) {
        return Jwt.withTokenValue("t").header("alg", "none").subject(user.getKeycloakId()).build();
    }

    private static User user(String email, String first, String last, UserStatus status) {
        User u = User.builder().keycloakId(UUID.randomUUID().toString()).email(email)
                .firstName(first).lastName(last).build();
        u.setStatus(status);
        return u;
    }

    private static Report report(User reporter, UUID targetId, ReportStatus status) {
        Report r = Report.builder().reporter(reporter).targetType(ReportTargetType.USER).targetId(targetId)
                .reason("Spam").build();
        r.setStatus(status);
        return r;
    }
}
