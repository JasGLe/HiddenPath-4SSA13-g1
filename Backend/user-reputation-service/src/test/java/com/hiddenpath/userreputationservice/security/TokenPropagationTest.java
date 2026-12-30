package com.hiddenpath.userreputationservice.security;

import com.hiddenpath.userreputationservice.config.FeignConfig;
import feign.RequestTemplate;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Token propagation through RabbitMQ: publisher header, listener context, Feign forwarding. */
class TokenPropagationTest {

    JwtDecoder decoder = mock(JwtDecoder.class);
    ServiceAccountTokenProvider serviceAccount = mock(ServiceAccountTokenProvider.class);
    JwtAuthenticationConverter converter = new com.hiddenpath.userreputationservice.config.SecurityConfig()
            .jwtAuthenticationConverter();
    RabbitListenerSecurityAdvice advice = new RabbitListenerSecurityAdvice(decoder, converter, serviceAccount);

    static Jwt jwt(String value, String sub, String... roles) {
        return Jwt.withTokenValue(value).header("alg", "RS256").subject(sub)
                .claim("iss", "http://localhost:8180/realms/hiddenpath")
                .claim("realm_access", Map.of("roles", List.of(roles)))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
    }

    static Message message(String authorization) {
        MessageProperties props = new MessageProperties();
        props.setConsumerQueue("test.queue");
        if (authorization != null) {
            props.setHeader("Authorization", authorization);
        }
        return new Message("{}".getBytes(), props);
    }

    /** Runs the advice around a fake listener and returns the authentication the listener saw. */
    Authentication seenByListener(Message message) throws Throwable {
        AtomicReference<Authentication> seen = new AtomicReference<>();
        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getArguments()).thenReturn(new Object[]{null, message});
        when(invocation.proceed()).thenAnswer(i -> {
            seen.set(SecurityContextHolder.getContext().getAuthentication());
            return null;
        });
        advice.invoke(invocation);
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .as("context cleared after the message").isNull();
        return seen.get();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publisher_addsCurrentUserToken() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt("user-jwt", "u1")));
        Message m = message(null);

        AmqpSecurityConfig.ADD_BEARER_TOKEN.postProcessMessage(m);

        assertThat((String) m.getMessageProperties().getHeader("Authorization")).isEqualTo("Bearer user-jwt");
    }

    @Test
    void publisher_withoutUser_addsNothing_andNeverOverwrites() {
        Message none = message(null);
        AmqpSecurityConfig.ADD_BEARER_TOKEN.postProcessMessage(none);
        assertThat((Object) none.getMessageProperties().getHeader("Authorization")).isNull();

        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt("user-jwt", "u1")));
        Message outbox = message("Bearer from-outbox");
        AmqpSecurityConfig.ADD_BEARER_TOKEN.postProcessMessage(outbox);
        assertThat((String) outbox.getMessageProperties().getHeader("Authorization")).isEqualTo("Bearer from-outbox");
    }

    @Test
    void listener_runsAsTheUserOfTheMessage_withSpringRoles() throws Throwable {
        when(decoder.decode("user-jwt")).thenReturn(jwt("user-jwt", "traveler-1", "traveler"));

        Authentication auth = seenByListener(message("Bearer user-jwt"));

        assertThat(auth).isInstanceOf(JwtAuthenticationToken.class);
        assertThat(auth.getName()).isEqualTo("traveler-1");
        assertThat(auth.getAuthorities()).extracting(GrantedAuthority::getAuthority).contains("ROLE_traveler").doesNotContain("ROLE_admin");
        verifyNoInteractions(serviceAccount);
    }

    @Test
    void listener_expiredUserToken_fallsBackToServiceAccount() throws Throwable {
        when(decoder.decode("old-jwt")).thenThrow(new BadJwtException("Jwt expired"));
        when(serviceAccount.tryToken()).thenReturn(Optional.of("sa-jwt"));
        when(decoder.decode("sa-jwt")).thenReturn(jwt("sa-jwt", "service-account-user-reputation-admin"));

        Authentication auth = seenByListener(message("Bearer old-jwt"));

        assertThat(auth.getName()).isEqualTo("service-account-user-reputation-admin");
    }

    @Test
    void listener_noTokenAndNoServiceAccount_runsUnauthenticated() throws Throwable {
        when(serviceAccount.tryToken()).thenReturn(Optional.empty());

        assertThat(seenByListener(message(null))).isNull();
    }

    @Test
    void listener_contextClearedEvenWhenListenerFails() throws Throwable {
        when(decoder.decode("user-jwt")).thenReturn(jwt("user-jwt", "u1"));
        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getArguments()).thenReturn(new Object[]{null, message("Bearer user-jwt")});
        when(invocation.proceed()).thenThrow(new IllegalStateException("boom"));

        try {
            advice.invoke(invocation);
        } catch (IllegalStateException expected) {
            // rethrown for the retry / DLQ
        }
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void feign_forwardsTokenOfTheSecurityContext() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt("user-jwt", "u1")));
        RequestTemplate template = new RequestTemplate();

        new FeignConfig().feignAuthInterceptor().apply(template);

        assertThat(template.headers().get("Authorization")).containsExactly("Bearer user-jwt");
    }
}
