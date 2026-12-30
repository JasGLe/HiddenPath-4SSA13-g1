package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.entity.enums.StatusChangeTrigger;
import com.hiddenpath.userreputationservice.entity.enums.TrustLevel;
import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.messaging.event.ReviewChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.ReviewCreatedEvent;
import com.hiddenpath.userreputationservice.messaging.event.TrustLevelChangedEvent;
import com.hiddenpath.userreputationservice.messaging.event.UserStatusChangedEvent;
import com.hiddenpath.userreputationservice.messaging.message.NotificationMessage;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpConnectException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;

import java.net.ConnectException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static com.hiddenpath.userreputationservice.messaging.MessagingNames.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReputationEventPublisherTest {

    RabbitTemplate rabbitTemplate = mock(RabbitTemplate.class);
    UserRepository users = mock(UserRepository.class);
    ReputationEventPublisher publisher =
            new ReputationEventPublisher(rabbitTemplate, new NotificationMessageFactory(users), 90);

    UUID guideId = UUID.randomUUID();

    @Test
    void reviewCreated_sendsNotificationOnly() {
        publisher.onReviewCreated(new ReviewCreatedEvent(UUID.randomUUID(), UUID.randomUUID(), guideId,
                UUID.randomUUID(), 5, "Great"));

        // the domain event review.created.v1 goes through the outbox (DomainEventOutbox), not from here
        verify(rabbitTemplate).convertAndSend(eq(NOTIFICATION_EXCHANGE), eq(REVIEW_RECEIVED_KEY),
                argThat((Object o) -> o instanceof NotificationMessage m && m.type().equals("REVIEW_RECEIVED")));
        verifyNoMoreInteractions(rabbitTemplate);
    }

    @Test
    void trustLevelChanged_sendsNotification() {
        publisher.onTrustLevelChanged(new TrustLevelChangedEvent(guideId, TrustLevel.NEWCOMER, TrustLevel.BRONZE, 3, 4.0, 0));

        verify(rabbitTemplate).convertAndSend(eq(NOTIFICATION_EXCHANGE), eq(TRUST_LEVEL_CHANGED_KEY),
                argThat((Object o) -> o instanceof NotificationMessage m && m.type().equals("TRUST_LEVEL_CHANGED")));
        verifyNoMoreInteractions(rabbitTemplate);
    }

    @Test
    void userStatusChanged_sendsNotification() {
        publisher.onUserStatusChanged(new UserStatusChangedEvent(guideId, UserStatus.ACTIVE, UserStatus.BANNED,
                StatusChangeTrigger.ADMIN, null));

        verify(rabbitTemplate).convertAndSend(eq(NOTIFICATION_EXCHANGE), eq(ACCOUNT_STATUS_CHANGED_KEY),
                argThat((Object o) -> o instanceof NotificationMessage m && m.type().equals("ACCOUNT_STATUS_CHANGED")));
    }

    @Test
    void reviewHiddenOrRestored_notifiesTheAuthor_butNotADeletion() {
        UUID authorId = UUID.randomUUID();
        for (ReviewChangedEvent.Change change : ReviewChangedEvent.Change.values()) {
            publisher.onReviewChanged(new ReviewChangedEvent(change, UUID.randomUUID(), UUID.randomUUID(), guideId, authorId));
        }

        for (String type : new String[]{"REVIEW_HIDDEN", "REVIEW_RESTORED"}) {
            verify(rabbitTemplate).convertAndSend(eq(NOTIFICATION_EXCHANGE), eq(REVIEW_VISIBILITY_KEY),
                    argThat((Object o) -> o instanceof NotificationMessage m && m.type().equals(type)
                            && m.userId().equals(authorId.toString())));
        }
        verifyNoMoreInteractions(rabbitTemplate);
    }

    @Test
    void brokerDown_doesNotThrow() {
        doThrow(new AmqpConnectException(new ConnectException("refused")))
                .when(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));

        assertThatCode(() -> publisher.onTrustLevelChanged(
                new TrustLevelChangedEvent(guideId, TrustLevel.NEWCOMER, TrustLevel.BRONZE, 3, 4.0, 0)))
                .doesNotThrowAnyException();
    }

    @Test
    void notificationJson_matchesNotificationServiceContract() {
        NotificationMessage m = new NotificationMessageFactory(users).trustLevelChanged(
                new TrustLevelChangedEvent(guideId, TrustLevel.NEWCOMER, TrustLevel.BRONZE, 3, 4.0, 0));

        Message amqp = new JacksonJsonMessageConverter().toMessage(m, new MessageProperties());
        String json = new String(amqp.getBody(), StandardCharsets.UTF_8);

        assertThat(amqp.getMessageProperties().getContentType()).isEqualTo("application/json");
        assertThat(json).contains("\"userId\":\"" + guideId + "\"")
                .contains("\"type\":\"TRUST_LEVEL_CHANGED\"")
                .contains("\"title\":\"You are now a BRONZE guide\"")
                .contains("\"eventId\":")
                .containsPattern("\"occurredAt\":\"\\d{4}-\\d{2}-\\d{2}T");
    }
}
