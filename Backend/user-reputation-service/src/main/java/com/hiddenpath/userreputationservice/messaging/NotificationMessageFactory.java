package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.GuideBadgeEarnedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReportDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewRepliedEvent;
import com.hiddenpath.userreputationservice.messaging.event.SuspensionAppealDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.messaging.message.NotificationMessage;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Turns reputation events into user-facing notifications (title + message written here). */
@Component
public class NotificationMessageFactory {

    static final int COMMENT_PREVIEW_LENGTH = 100;

    private final UserRepository users;
    private final Clock clock;

    @Autowired
    public NotificationMessageFactory(UserRepository users) {
        this(users, Clock.systemUTC());
    }

    NotificationMessageFactory(UserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    /** F5: the guide received a review. */
    public NotificationMessage reviewReceived(ReviewCreatedEvent e) {
        String text = "A traveler rated your experience " + e.rating() + "/5";
        String preview = preview(e.comment());
        text = preview == null ? text + "." : text + ": \"" + preview + "\"";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reviewId", e.reviewId());
        data.put("experienceId", e.experienceId());
        data.put("rating", e.rating());

        return build(e.guideId(), NotificationMessage.REVIEW_RECEIVED,
                "New " + e.rating() + "★ review", text, data);
    }

    /** F6: the guide's trust level went up or down. */
    public NotificationMessage trustLevelChanged(TrustLevelChangedEvent e) {
        String avg = String.format(Locale.ROOT, "%.1f", e.averageRating());
        String title;
        String text;
        if (e.isUpgrade()) {
            title = "You are now a " + e.newLevel() + " guide";
            text = "Congratulations! " + e.totalReviews() + " reviews, " + avg + "★ average and "
                    + e.publishedExperiences() + " published experiences got you from "
                    + e.previousLevel() + " to " + e.newLevel() + ".";
        } else {
            title = "Your trust level dropped to " + e.newLevel();
            text = "Your level changed from " + e.previousLevel() + " to " + e.newLevel()
                    + " (average " + avg + "★, " + e.publishedExperiences() + " published experiences)."
                    + " Keep your experiences published and your ratings up to recover it.";
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("previousLevel", e.previousLevel().name());
        data.put("newLevel", e.newLevel().name());
        data.put("direction", e.direction());
        data.put("totalReviews", e.totalReviews());
        data.put("averageRating", e.averageRating());
        data.put("publishedExperiences", e.publishedExperiences());

        return build(e.guideId(), NotificationMessage.TRUST_LEVEL_CHANGED, title, text, data);
    }

    /** F7: the user's account status changed (automatic moderation or admin). */
    public NotificationMessage accountStatusChanged(UserStatusChangedEvent e, int windowDays) {
        String title;
        String text;
        if (e.trigger() == StatusChangeTrigger.AUTO_REPORT_THRESHOLD) {
            title = "Your account has been suspended";
            text = "Your account was suspended after " + e.confirmedReports()
                    + " confirmed reports in the last " + windowDays + " days. If this is a mistake, you can appeal in the app.";
        } else if (e.newStatus() == UserStatus.ACTIVE) {
            title = "Your account is active again";
            text = "An administrator changed your account status from " + e.previousStatus()
                    + " to ACTIVE. Your account is active again.";
        } else {
            title = "Your account status changed";
            text = "An administrator changed your account status from " + e.previousStatus()
                    + " to " + e.newStatus() + ".";
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("previousStatus", e.previousStatus().name());
        data.put("newStatus", e.newStatus().name());
        data.put("trigger", e.trigger().name());
        if (e.confirmedReports() != null) {
            data.put("confirmedReports", e.confirmedReports());
        }

        return build(e.userId(), NotificationMessage.ACCOUNT_STATUS_CHANGED, title, text, data);
    }

    /** The user's guide application was approved or rejected. */
    public NotificationMessage guideApplicationDecided(GuideApplicationDecidedEvent e) {
        String title = e.approved() ? "You are now a guide" : "Your guide application was not accepted";
        String text = e.approved()
                ? "Welcome aboard! Your guide application was approved. Log in again to see your guide space."
                : "Your guide application was rejected.";
        text += teamNote(e.adminNote());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("applicationId", e.applicationId());
        data.put("approved", e.approved());
        return build(e.userId(), NotificationMessage.GUIDE_APPLICATION_DECIDED, title, text, data);
    }

    /** The user's suspension appeal was accepted or rejected. */
    public NotificationMessage appealDecided(SuspensionAppealDecidedEvent e) {
        String title = e.accepted() ? "Your appeal was accepted" : "Your appeal was rejected";
        String text = (e.accepted()
                ? "Your suspension was lifted and your account is active again."
                : "An administrator reviewed your appeal and kept the suspension of your account.")
                + teamNote(e.adminNote());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("appealId", e.appealId());
        data.put("accepted", e.accepted());
        return build(e.userId(), NotificationMessage.APPEAL_DECIDED, title, text, data);
    }

    /** The guide replied to the traveler's review. */
    public NotificationMessage reviewReplied(ReviewRepliedEvent e) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reviewId", e.reviewId());
        data.put("experienceId", e.experienceId());
        return build(e.authorId(), NotificationMessage.REVIEW_REPLIED, "The guide replied to your review",
                "\"" + preview(e.reply()) + "\"", data);
    }

    /** The traveler's review was hidden after a confirmed report, or shown again. The reporter is never named. */
    public NotificationMessage reviewVisibilityChanged(ReviewChangedEvent e) {
        boolean hidden = e.change() == ReviewChangedEvent.Change.HIDDEN;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reviewId", e.reviewId());
        data.put("experienceId", e.experienceId());
        return build(e.authorId(),
                hidden ? NotificationMessage.REVIEW_HIDDEN : NotificationMessage.REVIEW_RESTORED,
                hidden ? "Your review was hidden" : "Your review is visible again",
                hidden ? "An administrator confirmed a report on one of your reviews. It is no longer public and no "
                        + "longer counts in the guide's rating."
                        : "The report on one of your reviews was withdrawn. It is public again and counts in the "
                        + "guide's rating.", data);
    }

    /** The user's report was confirmed or rejected. The admin note is internal: it is not sent. */
    public NotificationMessage reportDecided(ReportDecidedEvent e) {
        boolean review = e.targetType() == ReportTargetType.REVIEW;
        String target = review ? "a review" : "a user";
        String text = e.confirmed()
                ? "An administrator confirmed your report about " + target + "."
                        + (review ? " The review is no longer public." : "") + " Thank you for keeping HiddenPath safe."
                : "An administrator checked your report about " + target + " and did not confirm it.";

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reportId", e.reportId());
        data.put("targetType", e.targetType().name());
        data.put("confirmed", e.confirmed());
        return build(e.reporterId(), NotificationMessage.REPORT_DECIDED,
                e.confirmed() ? "Your report was confirmed" : "Your report was not confirmed", text, data);
    }

    /** The guide earned a badge for the first time. */
    public NotificationMessage badgeEarned(GuideBadgeEarnedEvent e) {
        String name = switch (e.badge()) {
            case TOP_RATED -> "Top rated";
            case TEN_EXPERIENCES_COMPLETED -> "10 experiences completed";
        };
        String reason = switch (e.badge()) {
            case TOP_RATED -> "Travelers rate you among the best guides.";
            case TEN_EXPERIENCES_COMPLETED -> "Travelers completed 10 bookings with you.";
        };
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("badge", e.badge().name());
        return build(e.guideId(), NotificationMessage.BADGE_EARNED, "You earned the \"" + name + "\" badge",
                "Congratulations! " + reason + " The badge is now on your public profile.", data);
    }

    private NotificationMessage build(UUID recipient, String type, String title, String text,
                                      Map<String, Object> data) {
        return new NotificationMessage(UUID.randomUUID(), Instant.now(clock), MessagingNames.SOURCE,
                keycloakId(recipient), type, title, text, data);
    }

    /** notification-service finds a user's notifications by the "sub" of their token. */
    private String keycloakId(UUID userId) {
        return users.findById(userId).map(User::getKeycloakId).orElse(userId.toString());
    }

    private static String teamNote(String adminNote) {
        return adminNote == null || adminNote.isBlank() ? "" : " Note from the team: \"" + adminNote.strip() + "\"";
    }

    private static String preview(String comment) {
        if (comment == null || comment.isBlank()) {
            return null;
        }
        String c = comment.strip();
        return c.length() <= COMMENT_PREVIEW_LENGTH ? c : c.substring(0, COMMENT_PREVIEW_LENGTH) + "…";
    }
}
