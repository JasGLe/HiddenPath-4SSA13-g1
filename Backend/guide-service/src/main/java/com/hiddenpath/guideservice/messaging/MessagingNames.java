package com.hiddenpath.guideservice.messaging;

public final class MessagingNames {

    private MessagingNames() {}

    public static final String EXCHANGE = "hiddenpath.notifications";

    public static final String GUIDE_AVAILABILITY_UPDATED =
            "notification.guide.availability-updated";

    public static final String GUIDE_UNAVAILABILITY_DECLARED =
            "notification.guide.unavailability-declared";

    // Domain events shared by all services (Documentation/events/README.md)
    public static final String EVENTS_EXCHANGE = "hiddenpath.events";
    public static final String EVENTS_DLX = "hiddenpath.events.dlx";
    public static final String GUIDE_APPLICATION_DECIDED = "guide.application-decided.v1";
    public static final String GUIDE_EVENTS_QUEUE = "guide-service.guide-events";
    public static final String GUIDE_EVENTS_DLQ = GUIDE_EVENTS_QUEUE + ".dlq";
}