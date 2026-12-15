package com.hiddenpath.userreputationservice.dto;

import com.hiddenpath.userreputationservice.entity.GuideApplication;
import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.GuideApplicationStatus;

import java.time.Instant;
import java.util.UUID;

public record GuideApplicationResponse(
        UUID id, UUID applicantId, String applicantName, String applicantEmail,
        String city, String languages, String motivation,
        GuideApplicationStatus status, String adminNote, Instant createdAt, Instant decidedAt) {

    public static GuideApplicationResponse from(GuideApplication a) {
        User u = a.getApplicant();
        return new GuideApplicationResponse(a.getId(), u.getId(), u.getFirstName() + " " + u.getLastName(), u.getEmail(),
                a.getCity(), a.getLanguages(), a.getMotivation(), a.getStatus(), a.getAdminNote(),
                a.getCreatedAt(), a.getDecidedAt());
    }
}
