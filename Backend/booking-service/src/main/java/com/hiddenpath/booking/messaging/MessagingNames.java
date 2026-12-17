package com.hiddenpath.booking.messaging;

public final class MessagingNames {

    private MessagingNames() {
    }

    public static final String SOURCE = "booking-service";

    // ---- Domain events (hiddenpath.events) ----
    public static final String DOMAIN_EXCHANGE = "hiddenpath.events";
    public static final String DOMAIN_DLX = "hiddenpath.events.dlx";
    public static final int V1 = 1;

    // Published by booking-service
    public static final String BOOKING_CONFIRMED_DOMAIN_KEY = "booking.confirmed.v1";
    public static final String BOOKING_COMPLETED_DOMAIN_KEY = "booking.completed.v1";
    public static final String BOOKING_CANCELLED_DOMAIN_KEY = "booking.cancelled.v1";

    // Consumed from experience-service
    public static final String EXPERIENCE_PUBLISHED_KEY = "experience.published.v1";
    public static final String EXPERIENCE_UNPUBLISHED_KEY = "experience.unpublished.v1";
    public static final String EXPERIENCE_DELETED_KEY = "experience.deleted.v1";

    public static final String BOOKING_EXPERIENCE_QUEUE = "booking-service.experience-events";
    public static final String BOOKING_EXPERIENCE_DLQ = "booking-service.experience-events.dlq";

    // ---- Shared notification-service channel (unchanged) ----
    public static final String NOTIFICATION_EXCHANGE = "hiddenpath.notifications";
    public static final String NOTIFICATION_DLX = "hiddenpath.notifications.dlx";
    public static final String NOTIFICATION_QUEUE = "notification-service.notifications";
    public static final String NOTIFICATION_DLQ = "notification-service.notifications.dlq";
    public static final String NOTIFICATION_BINDING = "notification.#";

    public static final String BOOKING_CONFIRMED_KEY = "notification.booking.confirmed";
    public static final String BOOKING_CANCELLED_KEY = "notification.booking.cancelled";
    public static final String ACTIVITY_REMINDER_DUE_KEY = "notification.booking.activity-reminder-due";
}
