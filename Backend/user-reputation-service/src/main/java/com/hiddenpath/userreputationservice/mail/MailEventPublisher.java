package com.hiddenpath.userreputationservice.mail;

import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.messaging.MessagingNames;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationSubmittedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Turns business events into MailRequest messages on hiddenpath.mail, only after the DB commit.
 * The HTTP request never waits for SMTP, and a broker failure never fails the business action.
 */
@Slf4j
@Component
public class MailEventPublisher {

    static final String LOCALE = "fr";

    private final RabbitTemplate rabbitTemplate;
    private final UserRepository users;
    private final MailProperties properties;
    private final int moderationWindowDays;
    private final Clock clock;

    @Autowired
    public MailEventPublisher(RabbitTemplate rabbitTemplate,
                              UserRepository users,
                              MailProperties properties,
                              @Value("${reputation.moderation.window-days:90}") int moderationWindowDays) {
        this(rabbitTemplate, users, properties, moderationWindowDays, Clock.systemUTC());
    }

    MailEventPublisher(RabbitTemplate rabbitTemplate, UserRepository users, MailProperties properties,
                       int moderationWindowDays, Clock clock) {
        this.rabbitTemplate = rabbitTemplate;
        this.users = users;
        this.properties = properties;
        this.moderationWindowDays = moderationWindowDays;
        this.clock = clock;
    }

    /** M1: welcome email after the profile is created. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserCreated(UserCreatedEvent e) {
        publish(e.userId(), MailTemplate.WELCOME, Map.of());
    }

    /** M2: confirmation that the guide application was received. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onGuideApplicationSubmitted(GuideApplicationSubmittedEvent e) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("applicationId", e.applicationId().toString());
        params.put("city", e.city());
        publish(e.userId(), MailTemplate.GUIDE_APPLICATION_RECEIVED, params);
    }

    /** M3: guide application approved or rejected, with the admin's note. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onGuideApplicationDecided(GuideApplicationDecidedEvent e) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("applicationId", e.applicationId().toString());
        params.put("approved", e.approved());
        if (e.adminNote() != null && !e.adminNote().isBlank()) {
            params.put("adminNote", e.adminNote().strip());
        }
        publish(e.userId(), MailTemplate.GUIDE_APPLICATION_DECIDED, params);
    }

    /** M4: account suspended / banned / reactivated (automatic moderation or admin). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onUserStatusChanged(UserStatusChangedEvent e) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("previousStatus", e.previousStatus().name());
        params.put("newStatus", e.newStatus().name());
        params.put("trigger", e.trigger().name());
        if (e.trigger() == StatusChangeTrigger.AUTO_REPORT_THRESHOLD) {
            params.put("confirmedReports", e.confirmedReports());
            params.put("windowDays", moderationWindowDays);
        }
        publish(e.userId(), MailTemplate.ACCOUNT_STATUS_CHANGED, params);
    }

    private void publish(UUID userId, MailTemplate template, Map<String, Object> params) {
        if (!properties.enabled()) {
            return;
        }
        Optional<User> user = users.findById(userId);
        if (user.isEmpty() || user.get().getEmail() == null) {
            log.warn("No email address for user {}, {} email not sent", userId, template.id());
            return;
        }
        MailRequest request = new MailRequest(UUID.randomUUID(), Instant.now(clock), MessagingNames.SOURCE,
                template.id(), user.get().getEmail(), user.get().getFirstName(), LOCALE, params);
        try {
            rabbitTemplate.convertAndSend(MessagingNames.MAIL_EXCHANGE, template.routingKey(), request);
            log.info("Published {} email request {} for user {}", template.id(), request.eventId(), userId);
        } catch (AmqpException ex) {
            log.error("Could not publish {} email request for user {}: {}", template.id(), userId, ex.getMessage());
        }
    }
}
