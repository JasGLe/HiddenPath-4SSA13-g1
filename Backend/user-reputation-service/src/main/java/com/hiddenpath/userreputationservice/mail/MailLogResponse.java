package com.hiddenpath.userreputationservice.mail;

import java.time.Instant;
import java.util.UUID;

public record MailLogResponse(
        UUID id,
        UUID eventId,
        String template,
        String recipient,
        String subject,
        MailStatus status,
        int attempts,
        String error,
        String source,
        Instant createdAt,
        Instant sentAt) {

    public static MailLogResponse from(MailLog m) {
        return new MailLogResponse(m.getId(), m.getEventId(), m.getTemplate(), m.getRecipient(),
                m.getSubject(), m.getStatus(), m.getAttempts(), m.getError(), m.getSource(),
                m.getCreatedAt(), m.getSentAt());
    }
}
