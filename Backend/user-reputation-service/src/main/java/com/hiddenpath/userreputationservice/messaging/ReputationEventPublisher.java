package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.GuideBadgeEarnedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReportDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewRepliedEvent;
import com.hiddenpath.userreputationservice.messaging.event.SuspensionAppealDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import static com.hiddenpath.userreputationservice.messaging.MessagingNames.*;

/**
 * Sends reputation events to RabbitMQ only once the database transaction has committed:
 * a rolled-back change never produces a message. A broker failure is logged and does not
 * fail the HTTP request (the business change is already saved).
 */
@Slf4j
@Component
public class ReputationEventPublisher {

    private final RabbitTemplate rabbitTemplate;
    private final NotificationMessageFactory notifications;
    private final int moderationWindowDays;

    public ReputationEventPublisher(RabbitTemplate rabbitTemplate,
                                    NotificationMessageFactory notifications,
                                    @Value("${reputation.moderation.window-days:90}") int moderationWindowDays) {
        this.rabbitTemplate = rabbitTemplate;
        this.notifications = notifications;
        this.moderationWindowDays = moderationWindowDays;
    }

    /** F5: notification to the guide (the trust recompute goes through the outbox: review.created.v1). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReviewCreated(ReviewCreatedEvent e) {
        send(NOTIFICATION_EXCHANGE, REVIEW_RECEIVED_KEY, notifications.reviewReceived(e));
    }

    /** F6: notification to the guide. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTrustLevelChanged(TrustLevelChangedEvent e) {
        send(NOTIFICATION_EXCHANGE, TRUST_LEVEL_CHANGED_KEY, notifications.trustLevelChanged(e));
    }

    /** F7: notification to the user whose status changed. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserStatusChanged(UserStatusChangedEvent e) {
        send(NOTIFICATION_EXCHANGE, ACCOUNT_STATUS_CHANGED_KEY,
                notifications.accountStatusChanged(e, moderationWindowDays));
    }

    /** Guide application approved or rejected: notification to the applicant. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onGuideApplicationDecided(GuideApplicationDecidedEvent e) {
        send(NOTIFICATION_EXCHANGE, GUIDE_APPLICATION_DECIDED_KEY, notifications.guideApplicationDecided(e));
    }

    /** Suspension appeal accepted or rejected: notification to the user who appealed. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onAppealDecided(SuspensionAppealDecidedEvent e) {
        send(NOTIFICATION_EXCHANGE, APPEAL_DECIDED_KEY, notifications.appealDecided(e));
    }

    /** The guide replied to a review: notification to its author. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReviewReplied(ReviewRepliedEvent e) {
        send(NOTIFICATION_EXCHANGE, REVIEW_REPLIED_KEY, notifications.reviewReplied(e));
    }

    /** A review was hidden by a moderator, or shown again: notification to its author. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReviewChanged(ReviewChangedEvent e) {
        if (e.change() != ReviewChangedEvent.Change.DELETED) {
            send(NOTIFICATION_EXCHANGE, REVIEW_VISIBILITY_KEY, notifications.reviewVisibilityChanged(e));
        }
    }

    /** A report was confirmed or rejected: notification to the person who sent it. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onReportDecided(ReportDecidedEvent e) {
        send(NOTIFICATION_EXCHANGE, REPORT_DECIDED_KEY, notifications.reportDecided(e));
    }

    /** First time a guide earns a badge: notification to the guide. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBadgeEarned(GuideBadgeEarnedEvent e) {
        send(NOTIFICATION_EXCHANGE, BADGE_EARNED_KEY, notifications.badgeEarned(e));
    }

    private void send(String exchange, String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, payload);
            log.info("Published {} to {} [{}]", payload.getClass().getSimpleName(), exchange, routingKey);
        } catch (AmqpException ex) {
            log.error("Could not publish {} to {} [{}]: {}", payload.getClass().getSimpleName(),
                    exchange, routingKey, ex.getMessage());
        }
    }
}
