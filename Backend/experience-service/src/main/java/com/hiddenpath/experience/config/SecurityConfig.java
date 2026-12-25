package com.hiddenpath.experience.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Resource server: every request needs a valid Keycloak JWT (signature + "iss" claim checked
 * against spring.security.oauth2.resourceserver.jwt.issuer-uri). Keycloak realm roles
 * (realm_access.roles) are converted to ROLE_xxx authorities.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {


    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtAuthenticationConverter jwtAuthConverter) throws Exception {
        return http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        // public: Docker/Eureka healthcheck, info, load-balancing demo, OpenAPI JSON
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info",
                                "/api/experiences/instance", "/v3/api-docs", "/v3/api-docs/**").permitAll()
                        // sensitive actuator endpoints: admin only
                        .requestMatchers("/actuator/**").hasRole("admin")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(jwtAuthConverter))
                        .authenticationEntryPoint((req, res, ex) ->
                                write(req, res, HttpStatus.UNAUTHORIZED, "Jeton Bearer absent, invalide ou expire."))
                        .accessDeniedHandler((req, res, ex) ->
                                write(req, res, HttpStatus.FORBIDDEN, "Acces refuse : role insuffisant.")))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                write(req, res, HttpStatus.UNAUTHORIZED, "Jeton Bearer absent, invalide ou expire."))
                        .accessDeniedHandler((req, res, ex) ->
                                write(req, res, HttpStatus.FORBIDDEN, "Acces refuse : role insuffisant.")))
                .build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Map<String, Object> realmAccess = jwt.getClaim("realm_access");
            if (realmAccess == null || realmAccess.get("roles") == null) {
                return List.of();
            }
            @SuppressWarnings("unchecked")
            Collection<String> roles = (Collection<String>) realmAccess.get("roles");
            return roles.stream()
                    .map(r -> new SimpleGrantedAuthority("ROLE_" + r))
                    .collect(Collectors.toList());
        });
        return converter;
    }

    private static void write(HttpServletRequest req, HttpServletResponse res, HttpStatus status, String message)
            throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        String json = "{\"timestamp\":\"" + Instant.now() + "\",\"status\":" + status.value()
                + ",\"error\":\"" + status.getReasonPhrase() + "\",\"message\":\"" + message
                + "\",\"path\":\"" + req.getRequestURI().replace("\"", "") + "\"}";
        res.getWriter().write(json);
    }
}
