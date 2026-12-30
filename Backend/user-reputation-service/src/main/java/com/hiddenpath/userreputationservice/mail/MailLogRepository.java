package com.hiddenpath.userreputationservice.mail;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface MailLogRepository extends JpaRepository<MailLog, UUID> {

    Optional<MailLog> findByEventId(UUID eventId);

    Page<MailLog> findByStatus(MailStatus status, Pageable pageable);

    Page<MailLog> findByRecipientContainingIgnoreCase(String recipient, Pageable pageable);

    Page<MailLog> findByStatusAndRecipientContainingIgnoreCase(MailStatus status, String recipient, Pageable pageable);
}
