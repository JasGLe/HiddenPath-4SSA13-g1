package com.hiddenpath.guideservice.messaging;

public final class MessagingNames {

    private MessagingNames() {}

    public static final String EXCHANGE = "hiddenpath.notifications";

    public static final String GUIDE_PROFILE_CREATED =
            "notification.guide.profile-created";

    public static final String GUIDE_AVAILABILITY_UPDATED =
            "notification.guide.availability-updated";

    public static final String GUIDE_UNAVAILABILITY_DECLARED =
            "notification.guide.unavailability-declared";
}