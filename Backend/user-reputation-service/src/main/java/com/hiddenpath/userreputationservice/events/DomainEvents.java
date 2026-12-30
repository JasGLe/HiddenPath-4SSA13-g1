package com.hiddenpath.userreputationservice.events;

/**
 * Platform-wide domain events (PLAN-async-business-events.md).
 * One shared topic exchange; routing key = {@code <aggregate>.<event>.v<major>} = envelope type + version.
 */
public final class DomainEvents {

    private DomainEvents() {}

    public static final String SOURCE = "user-reputation-service";

    public static final String EXCHANGE = "hiddenpath.events";
    public static final String DLX = "hiddenpath.events.dlx";

    // ---- published by user-reputation (through the outbox) ----
    public static final String USER_CREATED = "user.created";
    public static final String USER_STATUS_CHANGED = "user.status-changed";
    public static final String GUIDE_SUSPENDED = "guide.suspended";
    public static final String GUIDE_TRUST_LEVEL_CHANGED = "guide.trust-level-changed";
    public static final String GUIDE_APPLICATION_DECIDED = "guide.application-decided";
    public static final String REVIEW_CREATED = "review.created";
    public static final String REVIEW_DELETED = "review.deleted";
    public static final String REVIEW_HIDDEN = "review.hidden";
    public static final String REVIEW_RESTORED = "review.restored";

    // ---- consumed by user-reputation (published by booking-service / experience-service) ----
    public static final String BOOKING_CONFIRMED = "booking.confirmed";
    public static final String BOOKING_COMPLETED = "booking.completed";
    public static final String BOOKING_CANCELLED = "booking.cancelled";
    public static final String EXPERIENCE_PUBLISHED = "experience.published";
    public static final String EXPERIENCE_UNPUBLISHED = "experience.unpublished";
    public static final String EXPERIENCE_DELETED = "experience.deleted";

    // ---- user-reputation queues (one per purpose, shared by all instances = competing consumers) ----
    public static final String REVIEW_EVENTS_QUEUE = "user-reputation.review-events";
    public static final String BOOKING_EVENTS_QUEUE = "user-reputation.booking-events";
    public static final String EXPERIENCE_EVENTS_QUEUE = "user-reputation.experience-events";

    public static final int V1 = 1;

    /** Routing key of an event type, e.g. {@code booking.completed} + 1 = {@code booking.completed.v1}. */
    public static String routingKey(String type, int version) {
        return type + ".v" + version;
    }

    public static String dlq(String queue) {
        return queue + ".dlq";
    }
}
