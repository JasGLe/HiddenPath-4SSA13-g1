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
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Set;

/**
 * Single place where the account status is enforced: a SUSPENDED or BANNED user gets 403 on every
 * write (anything but GET/HEAD/OPTIONS) under /api, except that a SUSPENDED user may call the
 * methods marked {@link AllowedWhenSuspended}. Reads stay open. A caller without a profile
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
                    .filter(user -> user.getStatus() != UserStatus.SUSPENDED || !allowedWhenSuspended(handler))
                    .ifPresent(user -> {
                        throw new AccessDeniedException("Your account is " + user.getStatus());
                    });
        }
        return true;
    }

    private static boolean allowedWhenSuspended(Object handler) {
        return handler instanceof HandlerMethod method && method.hasMethodAnnotation(AllowedWhenSuspended.class);
    }
}
