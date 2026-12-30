package com.hiddenpath.userreputationservice.messaging.event;

import com.hiddenpath.userreputationservice.entity.enums.GuideBadge;

import java.util.UUID;

/** Raised the first time a guide earns a badge. */
public record GuideBadgeEarnedEvent(UUID guideId, GuideBadge badge) {}
