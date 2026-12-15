package com.hiddenpath.userreputationservice.mail;

import com.hiddenpath.userreputationservice.entity.User;
import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationDecidedEvent;
import com.hiddenpath.userreputationservice.messaging.event.GuideApplicationSubmittedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.net.ConnectException;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.messaging.MessagingNames.MAIL_EXCHANGE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MailEventPublisherTest {

    RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    UserRepository users = mock(UserRepository.class);
    User sara = User.builder().id(UUID.randomUUID()).email("sara@h.p").firstName("Sara").lastName("B").build();

    MailEventPublisher publisher(boolean enabled) {
        return new MailEventPublisher(rabbitTemplate, users, new MailProperties(enabled, null, null), 90,
                Clock.systemUTC());
    }

    MailRequest sent(String routingKey) {
        ArgumentCaptor<Object> captor = ArgumentCaptor.forClass(Object.class);
        verify(rabbitTemplate).convertAndSend(eq(MAIL_EXCHANGE), eq(routingKey), captor.capture());
        return (MailRequest) captor.getValue();
    }

    @Test
    void userCreated_publishesWelcome() {
        when(users.findById(sara.getId())).thenReturn(Optional.of(sara));

        publisher(true).onUserCreated(new UserCreatedEvent(sara.getId()));

        MailRequest r = sent("mail.reputation.welcome");
        assertThat(r.template()).isEqualTo("welcome");
        assertThat(r.to()).isEqualTo("sara@h.p");
        assertThat(r.recipientName()).isEqualTo("Sara");
        assertThat(r.locale()).isEqualTo("fr");
        assertThat(r.eventId()).isNotNull();
    }

    @Test
    void guideApplication_submittedAndDecided() {
        when(users.findById(sara.getId())).thenReturn(Optional.of(sara));
        UUID appId = UUID.randomUUID();

        publisher(true).onGuideApplicationSubmitted(new GuideApplicationSubmittedEvent(appId, sara.getId(), "Tunis"));
        assertThat(sent("mail.reputation.guide-application-received").params()).containsEntry("city", "Tunis");

        publisher(true).onGuideApplicationDecided(new GuideApplicationDecidedEvent(appId, sara.getId(), false, " Too short "));
        assertThat(sent("mail.reputation.guide-application-decided").params())
                .containsEntry("approved", false).containsEntry("adminNote", "Too short");
    }

    @Test
    void autoSuspension_carriesReportCountAndWindow() {
        when(users.findById(sara.getId())).thenReturn(Optional.of(sara));

        publisher(true).onUserStatusChanged(new UserStatusChangedEvent(sara.getId(), UserStatus.ACTIVE,
                UserStatus.SUSPENDED, StatusChangeTrigger.AUTO_REPORT_THRESHOLD, 3L));

        assertThat(sent("mail.reputation.account-status-changed").params())
                .containsEntry("newStatus", "SUSPENDED").containsEntry("confirmedReports", 3L)
                .containsEntry("windowDays", 90);
    }

    @Test
    void disabled_orUnknownUser_publishesNothing() {
        publisher(false).onUserCreated(new UserCreatedEvent(sara.getId()));
        publisher(true).onUserCreated(new UserCreatedEvent(UUID.randomUUID()));

        verifyNoInteractions(rabbitTemplate);
    }

    @Test
    void brokerDown_doesNotThrow() {
        when(users.findById(sara.getId())).thenReturn(Optional.of(sara));
        doThrow(new AmqpConnectException(new ConnectException("refused")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        assertThatCode(() -> publisher(true).onUserCreated(new UserCreatedEvent(sara.getId()))).doesNotThrowAnyException();
    }
}
