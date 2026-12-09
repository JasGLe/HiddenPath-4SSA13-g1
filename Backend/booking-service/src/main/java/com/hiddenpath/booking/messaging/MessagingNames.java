package com.hiddenpath.booking.messaging;

public final class MessagingNames {

    private MessagingNames() {
    }

    public static final String SOURCE = "booking-service";

    // Shared notification-service channel (matches user-reputation-service / notification-service)
    public static final String NOTIFICATION_EXCHANGE = "hiddenpath.notifications";
    public static final String NOTIFICATION_DLX = "hiddenpath.notifications.dlx";
    public static final String NOTIFICATION_QUEUE = "notification-service.notifications";
    public static final String NOTIFICATION_DLQ = "notification-service.notifications.dlq";
    public static final String NOTIFICATION_BINDING = "notification.#";

    public static final String BOOKING_CONFIRMED_KEY = "notification.booking.confirmed";
    public static final String BOOKING_CANCELLED_KEY = "notification.booking.cancelled";
    public static final String ACTIVITY_REMINDER_DUE_KEY = "notification.booking.activity-reminder-due";

    // Consumed from experience-service
    public static final String EXPERIENCE_EXCHANGE = "experience.events";
    public static final String EXPERIENCE_DLX = "experience.events.dlx";
    public static final String EXPERIENCE_PUBLISHED_KEY = "experience.published";
    public static final String BOOKING_EXPERIENCE_PUBLISHED_QUEUE = "booking-service.experience-published";
    public static final String BOOKING_EXPERIENCE_PUBLISHED_DLQ = "booking-service.experience-published.dlq";
}
