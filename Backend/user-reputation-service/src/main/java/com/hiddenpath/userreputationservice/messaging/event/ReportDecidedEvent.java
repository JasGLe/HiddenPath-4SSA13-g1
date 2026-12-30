package com.hiddenpath.userreputationservice.messaging.event;

import com.hiddenpath.userreputationservice.entity.enums.ReportTargetType;

import java.util.UUID;

/** Raised when an admin confirms (RESOLVED) or rejects a report. */
public record ReportDecidedEvent(UUID reportId, UUID reporterId, ReportTargetType targetType, boolean confirmed) {}
