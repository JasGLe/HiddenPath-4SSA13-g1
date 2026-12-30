package com.hiddenpath.userreputationservice.mail;

import com.hiddenpath.userreputationservice.messaging.MessagingNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Consumes user-reputation.mail. SMTP errors are retried (spring.rabbitmq.listener.simple.retry.*)
 * then dead-lettered to user-reputation.mail.dlq; bad requests go to the DLQ at once.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MailListener {

    private final MailSenderService mailSenderService;

    @RabbitListener(queues = MessagingNames.MAIL_QUEUE)
    public void onMailRequest(MailRequest request) {
        log.info("Received email request {} ({}) for {}", request.eventId(), request.template(), request.to());
        mailSenderService.send(request);
    }
}
