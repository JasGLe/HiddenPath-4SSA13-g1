package com.hiddenpath.userreputationservice.security;

import org.aopalliance.aop.Advice;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.support.DefaultMessagePropertiesConverter;
import org.springframework.boot.amqp.autoconfigure.RabbitTemplateCustomizer;
import org.springframework.boot.amqp.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Propagates the Keycloak token through RabbitMQ (asynchronous calls).
 * <ul>
 *   <li>Publisher: every message sent while a user is authenticated gets an AMQP header
 *       "Authorization: Bearer &lt;jwt&gt;" (notifications, mails). Domain events go through the
 *       outbox, which stores the token with the row and sets the same header when it relays it.</li>
 *   <li>Consumer: {@link RabbitListenerSecurityAdvice} restores the security context before each
 *       @RabbitListener call.</li>
 * </ul>
 */
@Configuration
public class AmqpSecurityConfig {

    /** Header values up to this length are read as String (a Keycloak access token is ~1.5-2 KB). */
    static final int MAX_STRING_HEADER_LENGTH = 16 * 1024;

    /** Publisher side: adds the caller's token, never overwrites a header set explicitly. */
    static final MessagePostProcessor ADD_BEARER_TOKEN = message -> {
        if (message.getMessageProperties().getHeader(BearerTokens.HEADER) == null) {
            BearerTokens.current().ifPresent(token ->
                    message.getMessageProperties().setHeader(BearerTokens.HEADER, BearerTokens.PREFIX + token));
        }
        return message;
    };

    @Bean
    RabbitTemplateCustomizer bearerTokenPropagation() {
        return template -> template.addBeforePublishPostProcessors(ADD_BEARER_TOKEN);
    }

    @Bean
    RabbitListenerSecurityAdvice rabbitListenerSecurityAdvice(JwtDecoder jwtDecoder,
                                                              JwtAuthenticationConverter jwtAuthenticationConverter,
                                                              ServiceAccountTokenProvider serviceAccount) {
        return new RabbitListenerSecurityAdvice(jwtDecoder, jwtAuthenticationConverter, serviceAccount);
    }

    /**
     * Same factory Spring Boot would create (spring.rabbitmq.listener.simple.*, JSON converter,
     * retry), with the security advice added in front of the retry advice: the context is set once
     * per message and stays in place for every retry attempt.
     */
    @Bean
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(SimpleRabbitListenerContainerFactoryConfigurer configurer,
                                                                        ConnectionFactory connectionFactory,
                                                                        RabbitListenerSecurityAdvice securityAdvice) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        configurer.configure(factory, connectionFactory);
        List<Advice> chain = new ArrayList<>();
        chain.add(securityAdvice);
        if (factory.getAdviceChain() != null) {
            chain.addAll(Arrays.asList(factory.getAdviceChain()));
        }
        factory.setAdviceChain(chain.toArray(Advice[]::new));
        // A JWT is longer than 1024 chars: by default such a header arrives as a stream, not a String
        factory.setContainerCustomizer(container -> container.setMessagePropertiesConverter(
                new DefaultMessagePropertiesConverter(MAX_STRING_HEADER_LENGTH, true)));
        return factory;
    }
}
