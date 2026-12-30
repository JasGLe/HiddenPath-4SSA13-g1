package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.SuspensionAppeal;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.AppealStatus;

import java.time.Instant;
import java.util.UUID;

public record AppealResponse(
        UUID id, UUID userId, String userName, String userEmail, String message,
        AppealStatus status, String adminNote, Instant createdAt, Instant decidedAt) {

    public static AppealResponse from(SuspensionAppeal a) {
        User u = a.getUser();
        return new AppealResponse(a.getId(), u.getId(), u.getFirstName() + " " + u.getLastName(), u.getEmail(),
                a.getMessage(), a.getStatus(), a.getAdminNote(), a.getCreatedAt(), a.getDecidedAt());
    }
}
