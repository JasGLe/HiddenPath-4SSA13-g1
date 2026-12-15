package com.hiddenpath.userreputationservice.mail;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/** One row per email request: trace for the admin and protection against duplicate sends. */
@Entity
@Table(name = "mail_log")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MailLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** MailRequest.eventId: a redelivered message finds its row and is not sent again. */
    @Column(nullable = false, unique = true)
    private UUID eventId;

    @Column(nullable = false, length = 60)
    private String template;

    private String recipient;

    @Column(length = 300)
    private String subject;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private MailStatus status;

    /** Number of delivery attempts (1 when sent at the first try). */
    @Builder.Default
    private int attempts = 0;

    @Column(length = 1000)
    private String error;

    @Column(length = 60)
    private String source;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    private Instant sentAt;
}
