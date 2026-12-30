package com.hiddenpath.userreputationservice.security;

import lombok.extern.slf4j.Slf4j;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.amqp.core.Message;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Optional;

/**
 * Consumer side of the token propagation, wrapped around every @RabbitListener call:
 * <ol>
 *   <li>the message has an "Authorization: Bearer &lt;jwt&gt;" header (set by the publisher) and the
 *       token is still valid (same checks as an HTTP request: signature, expiry, iss) → the listener
 *       runs as that user;</li>
 *   <li>no header, or the token expired (message retried / replayed later) → it runs with this
 *       service's own account token (client credentials);</li>
 *   <li>no service account configured → it runs without authentication, as before.</li>
 * </ol>
 * The security context is always cleared afterwards, so a token never leaks to the next message
 * handled by the same thread. Feign calls made by the listener pick the token up through
 * {@link com.hiddenpath.userreputationservice.config.FeignConfig}.
 */
@Slf4j
public class RabbitListenerSecurityAdvice implements MethodInterceptor {

    private final JwtDecoder jwtDecoder;
    private final Converter<Jwt, ? extends AbstractAuthenticationToken> authenticationConverter;
    private final ServiceAccountTokenProvider serviceAccount;

    public RabbitListenerSecurityAdvice(JwtDecoder jwtDecoder,
                                        Converter<Jwt, ? extends AbstractAuthenticationToken> authenticationConverter,
                                        ServiceAccountTokenProvider serviceAccount) {
        this.jwtDecoder = jwtDecoder;
        this.authenticationConverter = authenticationConverter;
        this.serviceAccount = serviceAccount;
    }

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        Message message = findMessage(invocation.getArguments());
        try {
            authenticate(message).ifPresent(auth -> {
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(auth);
                SecurityContextHolder.setContext(context);
            });
            return invocation.proceed();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    Optional<AbstractAuthenticationToken> authenticate(Message message) {
        String queue = message == null ? "?" : message.getMessageProperties().getConsumerQueue();
        Optional<String> userToken = message == null ? Optional.empty()
                : BearerTokens.fromHeader(message.getMessageProperties().getHeader(BearerTokens.HEADER));
        if (userToken.isPresent()) {
            try {
                AbstractAuthenticationToken auth = authenticationConverter.convert(jwtDecoder.decode(userToken.get()));
                log.info("[{}] security context restored from the message: user token of {}", queue, username(auth));
                return Optional.of(auth);
            } catch (JwtException ex) {
                log.warn("[{}] user token in the message rejected ({}), falling back to the service account",
                        queue, ex.getMessage());
            }
        }
        Optional<String> serviceToken = serviceAccount.tryToken();
        if (serviceToken.isEmpty()) {
            log.debug("[{}] no user token and no service account: listener runs unauthenticated", queue);
            return Optional.empty();
        }
        try {
            AbstractAuthenticationToken auth = authenticationConverter.convert(jwtDecoder.decode(serviceToken.get()));
            log.info("[{}] no valid user token in the message: security context set with the service account ({})",
                    queue, username(auth));
            return Optional.of(auth);
        } catch (JwtException ex) {
            log.warn("[{}] service account token rejected: {}", queue, ex.getMessage());
            return Optional.empty();
        }
    }

    private static String username(AbstractAuthenticationToken auth) {
        if (auth instanceof JwtAuthenticationToken jwtAuth
                && jwtAuth.getToken().getClaimAsString("preferred_username") != null) {
            return jwtAuth.getToken().getClaimAsString("preferred_username");
        }
        return auth.getName();
    }

    private static Message findMessage(Object[] args) {
        for (Object arg : args) {
            if (arg instanceof Message m) {
                return m;
            }
        }
        return null;
    }
}
