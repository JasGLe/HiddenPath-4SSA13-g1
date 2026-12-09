package com.hiddenpath.userreputationservice.messaging.event;

import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;

import java.util.UUID;

/**
 * Spring application event raised when a user's account status changes (F7).
 * confirmedReports is only set for AUTO_REPORT_THRESHOLD.
 */
public record UserStatusChangedEvent(
        UUID userId,
        UserStatus previousStatus,
        UserStatus newStatus,
        StatusChangeTrigger trigger,
        Long confirmedReports) {}
