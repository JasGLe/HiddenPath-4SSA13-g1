package com.hiddenpath.userreputationservice.mail;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.mail.MailException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * Sends one MailRequest: idempotency check on eventId, render, SMTP send, mail_log row.
 * SMTP failures are rethrown so the listener retries them and finally dead-letters the message.
 */
@Slf4j
@Service
public class MailSenderService {

    private static final int MAX_ERROR_LENGTH = 1000;

    private final JavaMailSender mailSender;
    private final MailTemplateRenderer renderer;
    private final MailLogRepository mailLogs;
    private final MailProperties properties;
    private final Clock clock;

    @Autowired
    public MailSenderService(JavaMailSender mailSender, MailTemplateRenderer renderer,
                             MailLogRepository mailLogs, MailProperties properties) {
        this(mailSender, renderer, mailLogs, properties, Clock.systemUTC());
    }

    MailSenderService(JavaMailSender mailSender, MailTemplateRenderer renderer,
                      MailLogRepository mailLogs, MailProperties properties, Clock clock) {
        this.mailSender = mailSender;
        this.renderer = renderer;
        this.mailLogs = mailLogs;
        this.properties = properties;
        this.clock = clock;
    }

    public void send(MailRequest request) {
        if (request == null || request.eventId() == null) {
            throw new InvalidMailRequestException("Mail request without eventId");
        }
        MailLog entry = mailLogs.findByEventId(request.eventId()).orElse(null);
        if (entry != null && entry.getStatus() == MailStatus.SENT) {
            log.info("Email {} already sent to {}, duplicate delivery ignored", request.eventId(), entry.getRecipient());
            return;
        }
        if (entry == null) {
            entry = MailLog.builder()
                    .eventId(request.eventId())
                    .template(request.template() == null ? "?" : request.template())
                    .recipient(request.to())
                    .source(request.source())
                    .build();
        }
        entry.setAttempts(entry.getAttempts() + 1);

        MailTemplate template = MailTemplate.fromId(request.template()).orElse(null);
        if (template == null || request.to() == null || request.to().isBlank()) {
            String reason = template == null ? "Unknown mail template: " + request.template() : "Mail request without recipient";
            fail(entry, reason);
            throw new InvalidMailRequestException(reason);
        }

        RenderedMail mail;
        try {
            mail = renderer.render(template, request);
        } catch (RuntimeException e) {
            fail(entry, "Template error: " + e.getMessage());
            throw new InvalidMailRequestException("Template " + template.id() + " could not be rendered: " + e.getMessage());
        }
        entry.setSubject(mail.subject());

        try {
            mailSender.send(toMime(request.to(), mail));
        } catch (MailException e) {
            fail(entry, e.getMessage());
            log.warn("Email {} ({}) to {} failed (attempt {}): {}", request.eventId(), template.id(),
                    request.to(), entry.getAttempts(), e.getMessage());
            throw e;
        }

        entry.setStatus(MailStatus.SENT);
        entry.setError(null);
        entry.setSentAt(Instant.now(clock));
        mailLogs.save(entry);
        log.info("Email {} ({}) sent to {}", request.eventId(), template.id(), request.to());
    }

    private MimeMessage toMime(String to, RenderedMail mail) {
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(properties.from());
            helper.setTo(to);
            helper.setSubject(mail.subject());
            helper.setText(mail.html(), true);
        } catch (MessagingException e) {
            throw new MailPreparationException(e);
        }
        return message;
    }

    private void fail(MailLog entry, String error) {
        entry.setStatus(MailStatus.FAILED);
        entry.setError(error == null ? null : error.substring(0, Math.min(error.length(), MAX_ERROR_LENGTH)));
        mailLogs.save(entry);
    }
}
