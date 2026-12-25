package com.hiddenpath.userreputationservice.security;

import com.hiddenpath.userreputationservice.entity.enums.UserStatus;
import com.hiddenpath.userreputationservice.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * Single place where the account status is enforced: a SUSPENDED or BANNED user gets 403 on every
 * write (anything but GET/HEAD/OPTIONS) under /api. Reads stay open. A caller without a profile
 * yet passes, otherwise nobody could register (POST /api/users).
 */
@Component
@RequiredArgsConstructor
public class ActiveAccountInterceptor implements HandlerInterceptor {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final UserRepository users;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (READ_METHODS.contains(request.getMethod())) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            users.findByKeycloakId(jwtAuth.getToken().getSubject())
                    .filter(user -> user.getStatus() != UserStatus.ACTIVE)
                    .ifPresent(user -> {
                        throw new AccessDeniedException("Your account is " + user.getStatus());
                    });
        }
        return true;
    }
}
