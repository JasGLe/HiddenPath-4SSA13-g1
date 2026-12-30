package com.hiddenpath.userreputationservice.mail;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MailSenderServiceTest {

    JavaMailSender mailSender = mock(JavaMailSender.class);
    MailLogRepository mailLogs = mock(MailLogRepository.class);
    MailTemplateRenderer renderer = new MailTemplateRenderer(MailTemplateRendererTest.engine(),
            new MailProperties(true, null, null));
    MailSenderService service = new MailSenderService(mailSender, renderer, mailLogs,
            new MailProperties(true, "HiddenPath <no-reply@hiddenpath.local>", null));

    MailRequest welcome = new MailRequest(UUID.randomUUID(), Instant.now(), "user-reputation-service",
            "welcome", "sara@h.p", "Sara", "fr", Map.of());

    @BeforeEach
    void setUp() {
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
        when(mailLogs.findByEventId(any())).thenReturn(Optional.empty());
    }

    @Test
    void sendsAndLogsSent() throws Exception {
        service.send(welcome);

        ArgumentCaptor<MimeMessage> mime = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(mime.capture());
        assertThat(mime.getValue().getSubject()).isEqualTo("Bienvenue sur HiddenPath");
        assertThat(mime.getValue().getAllRecipients()[0].toString()).isEqualTo("sara@h.p");

        MailLog saved = lastSaved();
        assertThat(saved.getStatus()).isEqualTo(MailStatus.SENT);
        assertThat(saved.getAttempts()).isEqualTo(1);
        assertThat(saved.getSentAt()).isNotNull();
        assertThat(saved.getSubject()).isEqualTo("Bienvenue sur HiddenPath");
    }

    @Test
    void duplicateDelivery_isNotSentTwice() {
        when(mailLogs.findByEventId(welcome.eventId())).thenReturn(Optional.of(
                MailLog.builder().eventId(welcome.eventId()).template("welcome").status(MailStatus.SENT).attempts(1).build()));

        service.send(welcome);

        verify(mailSender, never()).send(any(MimeMessage.class));
        verify(mailLogs, never()).save(any());
    }

    @Test
    void smtpDown_logsFailedAndRethrowsForRetry() {
        doThrow(new MailSendException("Connection refused")).when(mailSender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> service.send(welcome)).isInstanceOf(MailSendException.class);

        MailLog saved = lastSaved();
        assertThat(saved.getStatus()).isEqualTo(MailStatus.FAILED);
        assertThat(saved.getError()).contains("Connection refused");
    }

    @Test
    void retryAfterFailure_marksSentWithAttemptCount() {
        when(mailLogs.findByEventId(welcome.eventId())).thenReturn(Optional.of(
                MailLog.builder().eventId(welcome.eventId()).template("welcome").recipient("sara@h.p")
                        .status(MailStatus.FAILED).attempts(1).error("Connection refused").build()));

        service.send(welcome);

        MailLog saved = lastSaved();
        assertThat(saved.getStatus()).isEqualTo(MailStatus.SENT);
        assertThat(saved.getAttempts()).isEqualTo(2);
        assertThat(saved.getError()).isNull();
    }

    @Test
    void unknownTemplate_orNoRecipient_goesStraightToDlq() {
        MailRequest unknown = new MailRequest(UUID.randomUUID(), Instant.now(), "x", "nope", "a@b.c", null, "fr", null);
        assertThatThrownBy(() -> service.send(unknown)).isInstanceOf(InvalidMailRequestException.class);

        MailRequest noTo = new MailRequest(UUID.randomUUID(), Instant.now(), "x", "welcome", " ", null, "fr", null);
        assertThatThrownBy(() -> service.send(noTo)).isInstanceOf(InvalidMailRequestException.class);

        verify(mailSender, never()).send(any(MimeMessage.class));
        assertThat(lastSaved().getStatus()).isEqualTo(MailStatus.FAILED);
    }

    private MailLog lastSaved() {
        ArgumentCaptor<MailLog> captor = ArgumentCaptor.forClass(MailLog.class);
        verify(mailLogs, atLeastOnce()).save(captor.capture());
        return captor.getValue();
    }
}
