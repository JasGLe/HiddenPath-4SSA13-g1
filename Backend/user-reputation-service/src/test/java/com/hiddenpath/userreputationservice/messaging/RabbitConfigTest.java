package com.hiddenpath.userreputationservice.messaging;

import com.hiddenpath.userreputationservice.mail.InvalidMailRequestException;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.mail.MailSendException;

import static org.assertj.core.api.Assertions.assertThat;

class RabbitConfigTest {

    @Test
    void rejectedMessagesAreNotRetried_technicalErrorsAre() {
        assertThat(RabbitConfig.isRetryable(new ListenerExecutionFailedException("x",
                new InvalidMailRequestException("Unknown mail template: nope")))).isFalse();
        assertThat(RabbitConfig.isRetryable(new ListenerExecutionFailedException("x",
                new MailSendException("Connection refused")))).isTrue();
        assertThat(RabbitConfig.isRetryable(new ListenerExecutionFailedException("Failed to convert message",
                new MessageConversionException("not JSON")))).isFalse();
    }
}
