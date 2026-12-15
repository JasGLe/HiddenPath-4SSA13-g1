package com.hiddenpath.userreputationservice.config;

import com.hiddenpath.userreputationservice.security.BearerTokens;
import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Forwards the caller's Keycloak JWT to downstream services so that a secured provider sees
 * the same user. The token comes from the security context, so it works both during an HTTP
 * request and inside a RabbitMQ listener (context restored by RabbitListenerSecurityAdvice).
 * An unsecured provider simply ignores the header.
 */
@Configuration
public class FeignConfig {

    @Bean
    public RequestInterceptor feignAuthInterceptor() {
        return template -> {
            if (template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                return;
            }
            BearerTokens.current().ifPresentOrElse(
                    token -> template.header(HttpHeaders.AUTHORIZATION, BearerTokens.PREFIX + token),
                    () -> {
                        // fallback: raw header of the current HTTP request (e.g. a permitAll endpoint)
                        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                            String auth = attrs.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                            if (auth != null) {
                                template.header(HttpHeaders.AUTHORIZATION, auth);
                            }
                        }
                    });
        };
    }
}
