package com.hiddenpath.experience.tracing;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Entry point of the traceability: reuses the X-Correlation-Id sent by the caller (gateway, another
 * service, Postman) or creates one, exposes it to the logs (MDC) and returns it in the response.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(Correlation.HEADER);
        UUID id = header == null || header.isBlank() ? UUID.randomUUID() : Correlation.parse(header);
        request.setAttribute(Correlation.KEY, id);
        response.setHeader(Correlation.HEADER, id.toString());
        MDC.put(Correlation.KEY, id.toString());
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(Correlation.KEY);
        }
    }
}
