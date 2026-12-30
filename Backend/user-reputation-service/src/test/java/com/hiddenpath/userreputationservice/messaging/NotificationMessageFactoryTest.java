package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.entity.enums.GuideBadge;
import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.messaging.event.GuideBadgeEarnedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReportDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewRepliedEvent;
import com.hiddenpath.userreputationservice.messaging.event.SuspensionAppealDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.messaging.message.NotificationMessage;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;

class NotificationMessageFactoryTest {

    Instant now = Instant.parse("2026-12-09T10:15:30Z");
    UserRepository users = mock(UserRepository.class);
    NotificationMessageFactory factory = new NotificationMessageFactory(users, Clock.fixed(now, ZoneOffset.UTC));
    UUID userId = UUID.randomUUID();

    @Test
    void reviewReceived_withComment() {
        NotificationMessage m = factory.reviewReceived(new ReviewCreatedEvent(UUID.randomUUID(), UUID.randomUUID(),
                userId, UUID.randomUUID(), 5, "Amazing hidden spots"));

        assertThat(m.userId()).isEqualTo(userId.toString());
        assertThat(m.type()).isEqualTo("REVIEW_RECEIVED");
        assertThat(m.title()).isEqualTo("New 5★ review");
        assertThat(m.message()).isEqualTo("A traveler rated your experience 5/5: \"Amazing hidden spots\"");
        assertThat(m.source()).isEqualTo("user-reputation-service");
        assertThat(m.occurredAt()).isEqualTo(now);
        assertThat(m.eventId()).isNotNull();
        assertThat(m.data()).containsEntry("rating", 5);
    }

    @Test
    void notificationsAreAddressedToTheKeycloakId() {
        when(users.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).keycloakId("kc-guide").build()));

        assertThat(factory.reviewReceived(new ReviewCreatedEvent(UUID.randomUUID(), UUID.randomUUID(),
                userId, UUID.randomUUID(), 5, null)).userId()).isEqualTo("kc-guide");
        assertThat(factory.trustLevelChanged(new TrustLevelChangedEvent(userId,
                TrustLevel.BRONZE, TrustLevel.SILVER, 12, 3.8, 2)).userId()).isEqualTo("kc-guide");
        assertThat(factory.accountStatusChanged(new UserStatusChangedEvent(userId, UserStatus.ACTIVE,
                UserStatus.BANNED, StatusChangeTrigger.ADMIN, null), 90).userId()).isEqualTo("kc-guide");
    }

    @Test
    void reviewReceived_emptyAndLongComment() {
        NotificationMessage empty = factory.reviewReceived(new ReviewCreatedEvent(UUID.randomUUID(),
                UUID.randomUUID(), userId, UUID.randomUUID(), 4, "  "));
        assertThat(empty.message()).isEqualTo("A traveler rated your experience 4/5.");

        NotificationMessage longOne = factory.reviewReceived(new ReviewCreatedEvent(UUID.randomUUID(),
                UUID.randomUUID(), userId, UUID.randomUUID(), 3, "x".repeat(300)));
        assertThat(longOne.message()).endsWith("x…\"").hasSize("A traveler rated your experience 3/5: \"".length() + 100 + 2);
    }

    @Test
    void trustLevel_upgradeAndDowngrade() {
        NotificationMessage up = factory.trustLevelChanged(
                new TrustLevelChangedEvent(userId, TrustLevel.BRONZE, TrustLevel.SILVER, 12, 3.8, 2));
        assertThat(up.title()).isEqualTo("You are now a SILVER guide");
        assertThat(up.message()).isEqualTo("Congratulations! 12 reviews, 3.8★ average and 2 published "
                + "experiences got you from BRONZE to SILVER.");
        assertThat(up.data()).containsEntry("direction", "UPGRADE");

        NotificationMessage down = factory.trustLevelChanged(
                new TrustLevelChangedEvent(userId, TrustLevel.SILVER, TrustLevel.BRONZE, 12, 3.2, 0));
        assertThat(down.title()).isEqualTo("Your trust level dropped to BRONZE");
        assertThat(down.message()).startsWith("Your level changed from SILVER to BRONZE (average 3.2★, 0 published");
        assertThat(down.data()).containsEntry("direction", "DOWNGRADE");
    }

    @Test
    void accountStatus_autoAdminAndReactivation() {
        NotificationMessage auto = factory.accountStatusChanged(new UserStatusChangedEvent(userId,
                UserStatus.ACTIVE, UserStatus.SUSPENDED, StatusChangeTrigger.AUTO_REPORT_THRESHOLD, 3L), 90);
        assertThat(auto.title()).isEqualTo("Your account has been suspended");
        assertThat(auto.message()).contains("3 confirmed reports in the last 90 days");
        assertThat(auto.data()).containsEntry("trigger", "AUTO_REPORT_THRESHOLD").containsEntry("confirmedReports", 3L);

        NotificationMessage admin = factory.accountStatusChanged(new UserStatusChangedEvent(userId,
                UserStatus.ACTIVE, UserStatus.BANNED, StatusChangeTrigger.ADMIN, null), 90);
        assertThat(admin.message()).isEqualTo("An administrator changed your account status from ACTIVE to BANNED.");
        assertThat(admin.data()).doesNotContainKey("confirmedReports");

        NotificationMessage back = factory.accountStatusChanged(new UserStatusChangedEvent(userId,
                UserStatus.SUSPENDED, UserStatus.ACTIVE, StatusChangeTrigger.ADMIN, null), 90);
        assertThat(back.title()).isEqualTo("Your account is active again");
    }

    @Test
    void guideApplicationDecided_approvedWithNote() {
        NotificationMessage m = factory.guideApplicationDecided(
                new com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent(UUID.randomUUID(), userId, true, "Welcome!"));

        assertThat(m.userId()).isEqualTo(userId.toString());
        assertThat(m.type()).isEqualTo("GUIDE_APPLICATION_DECIDED");
        assertThat(m.title()).isEqualTo("You are now a guide");
        assertThat(m.message()).endsWith("Note from the team: \"Welcome!\"");
        assertThat(m.data()).containsEntry("approved", true);
    }

    @Test
    void guideApplicationDecided_rejectedWithoutNote() {
        NotificationMessage m = factory.guideApplicationDecided(
                new com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent(UUID.randomUUID(), userId, false, " "));

        assertThat(m.title()).isEqualTo("Your guide application was not accepted");
        assertThat(m.message()).isEqualTo("Your guide application was rejected.");
    }

    @Test
    void appealDecided_rejectedWithNote_andAcceptedWithout() {
        NotificationMessage no = factory.appealDecided(
                new SuspensionAppealDecidedEvent(UUID.randomUUID(), userId, false, " Three people confirmed it "));
        assertThat(no.type()).isEqualTo("APPEAL_DECIDED");
        assertThat(no.title()).isEqualTo("Your appeal was rejected");
        assertThat(no.message()).isEqualTo("An administrator reviewed your appeal and kept the suspension of your "
                + "account. Note from the team: \"Three people confirmed it\"");
        assertThat(no.data()).containsEntry("accepted", false);

        NotificationMessage yes = factory.appealDecided(
                new SuspensionAppealDecidedEvent(UUID.randomUUID(), userId, true, null));
        assertThat(yes.title()).isEqualTo("Your appeal was accepted");
        assertThat(yes.message()).isEqualTo("Your suspension was lifted and your account is active again.");
        assertThat(yes.data()).containsEntry("accepted", true);
    }

    @Test
    void reviewReplied_isAddressedToTheAuthor() {
        when(users.findById(userId)).thenReturn(Optional.of(User.builder().id(userId).keycloakId("kc-author").build()));

        NotificationMessage m = factory.reviewReplied(
                new ReviewRepliedEvent(UUID.randomUUID(), UUID.randomUUID(), userId, "Thank you! " + "x".repeat(200)));

        assertThat(m.userId()).isEqualTo("kc-author");
        assertThat(m.type()).isEqualTo("REVIEW_REPLIED");
        assertThat(m.title()).isEqualTo("The guide replied to your review");
        assertThat(m.message()).startsWith("\"Thank you! xx").endsWith("x…\"").hasSize(100 + 3);
        assertThat(m.data()).containsKeys("reviewId", "experienceId");
    }

    @Test
    void reportDecided_saysWhatHappened() {
        NotificationMessage yes = factory.reportDecided(
                new ReportDecidedEvent(UUID.randomUUID(), userId, ReportTargetType.REVIEW, true));
        assertThat(yes.type()).isEqualTo("REPORT_DECIDED");
        assertThat(yes.title()).isEqualTo("Your report was confirmed");
        assertThat(yes.message()).isEqualTo("An administrator confirmed your report about a review. "
                + "The review is no longer public. Thank you for keeping HiddenPath safe.");

        NotificationMessage no = factory.reportDecided(
                new ReportDecidedEvent(UUID.randomUUID(), userId, ReportTargetType.USER, false));
        assertThat(no.title()).isEqualTo("Your report was not confirmed");
        assertThat(no.message()).isEqualTo("An administrator checked your report about a user and did not confirm it.");
        assertThat(no.data()).containsEntry("confirmed", false).containsEntry("targetType", "USER");
    }

    @Test
    void badgeEarned_namesTheBadge() {
        NotificationMessage m = factory.badgeEarned(new GuideBadgeEarnedEvent(userId, GuideBadge.TOP_RATED));

        assertThat(m.type()).isEqualTo("BADGE_EARNED");
        assertThat(m.title()).isEqualTo("You earned the \"Top rated\" badge");
        assertThat(m.data()).containsEntry("badge", "TOP_RATED");
        assertThat(factory.badgeEarned(new GuideBadgeEarnedEvent(userId, GuideBadge.TEN_EXPERIENCES_COMPLETED)).title())
                .isEqualTo("You earned the \"10 experiences completed\" badge");
    }
}
