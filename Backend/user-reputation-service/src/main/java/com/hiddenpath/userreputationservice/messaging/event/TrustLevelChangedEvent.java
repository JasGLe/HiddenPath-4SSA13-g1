package com.hiddenpath.userreputationservice.messaging.event;

import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;

import java.util.UUID;

/** Spring application event raised by TrustLevelService when a guide's level changes (F6). */
public record TrustLevelChangedEvent(
        UUID guideId,
        TrustLevel previousLevel,
        TrustLevel newLevel,
        long totalReviews,
        double averageRating,
        long publishedExperiences) {

    public boolean isUpgrade() {
        return newLevel.ordinal() > previousLevel.ordinal();
    }

    public String direction() {
        return isUpgrade() ? "UPGRADE" : "DOWNGRADE";
    }
}
