package com.hiddenpath.apigateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;

/**
 * The gateway is reactive (WebFlux), so it uses SecurityWebFilterChain instead of the servlet
 * SecurityFilterChain of the microservices.
 * <p>
 * Every route needs a valid Keycloak token (all pages of the app require a login): a request
 * without one is refused here with 401, before reaching any service. The token is forwarded
 * unchanged, so each service still checks the roles itself (admin, guide, traveler).
 */
@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain springSecurityFilterChain(ServerHttpSecurity http) {
        return http
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(ex -> ex
                        // CORS preflight from the Angular app never carries a token
                        .pathMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .pathMatchers(
                                "/actuator/**",
                                // central Swagger UI and the docs of every service
                                "/swagger-ui.html", "/swagger-ui/**", "/webjars/**",
                                "/v3/api-docs/**", "/*/v3/api-docs/**",
                                "/notification-service/swagger/**",
                                // circuit breaker fallback (internal forward)
                                "/fallback/**",
                                // load-balancing demo (Postman folder 13): which replica answered
                                "/user-reputation-service/api/users/instance",
                                "/experience-service/api/experiences/instance"
                        ).permitAll()
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth -> oauth.jwt(Customizer.withDefaults()))
                .build();
    }
}
