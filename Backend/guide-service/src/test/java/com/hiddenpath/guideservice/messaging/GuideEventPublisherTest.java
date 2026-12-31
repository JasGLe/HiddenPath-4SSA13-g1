package com.hiddenpath.guideservice.messaging;

import com.hiddenpath.guideservice.enums.SlotStatus;
import com.hiddenpath.guideservice.messaging.event.GuideAvailabilityUpdatedEvent;
import com.hiddenpath.guideservice.messaging.event.GuideUnavailabilityDeclaredEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/** Every message has the fields notification-service requires: userId, type, title, message. */
class GuideEventPublisherTest {

    private static final String GUIDE = "11111111-1111-1111-1111-111111111111";
    private static final LocalDateTime START = LocalDateTime.of(2027, 1, 10, 9, 0);

    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final GuideEventPublisher publisher = new GuideEventPublisher(rabbit);

    @Test
    void newSlot() {
        publisher.onGuideAvailabilityUpdated(new GuideAvailabilityUpdatedEvent(
                1L, GUIDE, 5L, START, START.plusHours(3), SlotStatus.AVAILABLE, Instant.now()));
        NotificationMessage message = sent(MessagingNames.GUIDE_AVAILABILITY_UPDATED);
        check(message, "GUIDE_AVAILABILITY_UPDATED");
        assertThat(message.message())
                .isEqualTo("You are available from 10 Jan 2027 at 09:00 to 10 Jan 2027 at 12:00.");
    }

    @Test
    void newUnavailability() {
        publisher.onGuideUnavailabilityDeclared(new GuideUnavailabilityDeclaredEvent(
                1L, GUIDE, 3L, START, START.plusDays(1), Instant.now()));
        check(sent(MessagingNames.GUIDE_UNAVAILABILITY_DECLARED), "GUIDE_UNAVAILABILITY_DECLARED");
    }

    private NotificationMessage sent(String routingKey) {
        ArgumentCaptor<Object> body = ArgumentCaptor.forClass(Object.class);
        verify(rabbit).convertAndSend(eq(MessagingNames.EXCHANGE), eq(routingKey), body.capture());
        return (NotificationMessage) body.getValue();
    }

    private static void check(NotificationMessage message, String type) {
        assertThat(message.userId()).isEqualTo(GUIDE);
        assertThat(message.type()).isEqualTo(type);
        assertThat(message.title()).isNotBlank();
        assertThat(message.message()).isNotBlank();
        String json = new String(new RabbitConfig().jsonMessageConverter()
                .toMessage(message, new MessageProperties()).getBody(), StandardCharsets.UTF_8);
        assertThat(json).contains("\"userId\":\"" + GUIDE + "\"", "\"type\":\"" + type + "\"", "\"title\":",
                "\"message\":", "\"occurredAt\":\"20");
    }
}
