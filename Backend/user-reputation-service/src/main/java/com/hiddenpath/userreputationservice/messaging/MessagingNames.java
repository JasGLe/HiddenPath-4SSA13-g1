package com.hiddenpath.userreputationservice.messaging;

/**
 * RabbitMQ names shared with the other services.
 * The notification exchange/queue are also declared by notification-service:
 * names and arguments must stay identical on both sides.
 */
public final class MessagingNames {

    private MessagingNames() {}

    public static final String SOURCE = "user-reputation-service";

    // Domain events (review.created → trust recompute…) live on hiddenpath.events: see events.DomainEvents

    // Shared notification-service channel
    public static final String NOTIFICATION_EXCHANGE = "hiddenpath.notifications";
    public static final String NOTIFICATION_DLX = "hiddenpath.notifications.dlx";
    public static final String NOTIFICATION_QUEUE = "notification-service.notifications";
    public static final String NOTIFICATION_DLQ = "notification-service.notifications.dlq";
    public static final String NOTIFICATION_BINDING = "notification.#";

    public static final String REVIEW_RECEIVED_KEY = "notification.reputation.review-received";
    public static final String TRUST_LEVEL_CHANGED_KEY = "notification.reputation.trust-level-changed";
    public static final String ACCOUNT_STATUS_CHANGED_KEY = "notification.reputation.account-status-changed";
    public static final String GUIDE_APPLICATION_DECIDED_KEY = "notification.reputation.guide-application-decided";
    public static final String APPEAL_DECIDED_KEY = "notification.reputation.appeal-decided";
    public static final String REVIEW_REPLIED_KEY = "notification.reputation.review-replied";
    public static final String REVIEW_VISIBILITY_KEY = "notification.reputation.review-visibility";
    public static final String REPORT_DECIDED_KEY = "notification.reputation.report-decided";
    public static final String BADGE_EARNED_KEY = "notification.reputation.badge-earned";

    // Async mail service: user-reputation publishes MailRequest, MailListener sends it by SMTP
    public static final String MAIL_EXCHANGE = "hiddenpath.mail";
    public static final String MAIL_DLX = "hiddenpath.mail.dlx";
    public static final String MAIL_QUEUE = "user-reputation.mail";
    public static final String MAIL_DLQ = "user-reputation.mail.dlq";
    public static final String MAIL_BINDING = "mail.reputation.#";
}
