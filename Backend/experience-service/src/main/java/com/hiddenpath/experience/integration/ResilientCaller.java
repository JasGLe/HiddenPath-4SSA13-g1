package com.hiddenpath.experience.integration;

import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.micrometer.tagged.TaggedRetryMetrics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.github.resilience4j.timelimiter.TimeLimiter;
import io.github.resilience4j.timelimiter.TimeLimiterConfig;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Wraps every synchronous call to another microservice (GuideClient, ReputationClient) in
 * Retry( CircuitBreaker( TimeLimiter( Feign call ) ) ).
 * <ul>
 *   <li>4xx answers (404, 401, 403...) are business answers: neither retried nor counted as failures.</li>
 *   <li>404 -> 404, 401/403 -> 401, anything else (timeout, 5xx, connection refused, open circuit)
 *       -> 503 with the name of the service concerned.</li>
 * </ul>
 * Request attributes and security context are copied to the worker thread so that the
 * FeignAuthConfig interceptor still forwards the caller's JWT (token propagation).
 */
@Component
public class ResilientCaller {

    private final CircuitBreakerRegistry circuitBreakers;
    private final RetryRegistry retries;
    private final TimeLimiter timeLimiter;
    private Consumer<String> faultInjector = service -> { };
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "feign-resilient");
        t.setDaemon(true);
        return t;
    });

    public ResilientCaller(@Value("${resilience.timeout-ms:3000}") long timeoutMs,
                           @Value("${resilience.retry.max-attempts:3}") int maxAttempts,
                           @Value("${resilience.retry.wait-ms:300}") long waitMs,
                           @Value("${resilience.cb.failure-rate:50}") float failureRate,
                           @Value("${resilience.cb.window:10}") int window,
                           @Value("${resilience.cb.open-seconds:15}") long openSeconds,
                           ObjectProvider<MeterRegistry> meterRegistry) {
        this.circuitBreakers = CircuitBreakerRegistry.of(CircuitBreakerConfig.custom()
                .failureRateThreshold(failureRate)
                .slidingWindowSize(window)
                .minimumNumberOfCalls(Math.min(window, 5))
                .waitDurationInOpenState(Duration.ofSeconds(openSeconds))
                .permittedNumberOfCallsInHalfOpenState(2)
                .ignoreExceptions(FeignException.FeignClientException.class)
                .build());
        this.retries = RetryRegistry.of(RetryConfig.custom()
                .maxAttempts(maxAttempts)
                .waitDuration(Duration.ofMillis(waitMs))
                .retryOnException(ResilientCaller::isTransient)
                .build());
        this.timeLimiter = TimeLimiter.of(TimeLimiterConfig.custom()
                .timeoutDuration(Duration.ofMillis(timeoutMs))
                .cancelRunningFuture(true)
                .build());
        MeterRegistry registry = meterRegistry == null ? null : meterRegistry.getIfAvailable();
        if (registry != null) {
            TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(circuitBreakers).bindTo(registry);
            TaggedRetryMetrics.ofRetryRegistry(retries).bindTo(registry);
        }
    }

    public <T> T call(String service, Supplier<T> action) {
        CircuitBreaker cb = circuitBreakers.circuitBreaker(service);
        Retry retry = retries.retry(service);
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        SecurityContext security = SecurityContextHolder.getContext();

        Supplier<T> limited = () -> {
            try {
                return timeLimiter.executeFutureSupplier(() -> CompletableFuture.supplyAsync(() -> {
                    RequestContextHolder.setRequestAttributes(attrs);
                    SecurityContextHolder.setContext(security);
                    try {
                        faultInjector.accept(service);
                        return action.get();
                    } finally {
                        RequestContextHolder.resetRequestAttributes();
                        SecurityContextHolder.clearContext();
                    }
                }, executor));
            } catch (RuntimeException e) {
                throw e;
            } catch (Exception e) {
                throw new RemoteCallException(e);
            }
        };
        try {
            return Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(cb, limited)).get();
        } catch (RuntimeException e) {
            throw translate(service, unwrap(e));
        }
    }

    public CircuitBreaker.State state(String service) {
        return circuitBreakers.circuitBreaker(service).getState();
    }

    /** Demo tool (chaos mode): called before every remote call, may add latency or fail. */
    @Autowired(required = false)
    public void setFaultInjector(ChaosService chaos) {
        this.faultInjector = chaos::apply;
    }

    /**
     * Same as call(), started on another thread with the context of the request (JWT, correlation id):
     * several microservices are called in parallel and each failure stays isolated in its future.
     */
    public <T> CompletableFuture<T> callAsync(String service, Supplier<T> action) {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        SecurityContext security = SecurityContextHolder.getContext();
        Map<String, String> logContext = MDC.getCopyOfContextMap();
        return CompletableFuture.supplyAsync(() -> {
            RequestContextHolder.setRequestAttributes(attrs);
            SecurityContextHolder.setContext(security);
            if (logContext != null) {
                MDC.setContextMap(logContext);
            }
            try {
                return call(service, action);
            } finally {
                RequestContextHolder.resetRequestAttributes();
                SecurityContextHolder.clearContext();
                MDC.clear();
            }
        }, executor);
    }

    /** State of a circuit breaker, shown by GET /api/experiences/resilience/state. */
    public BreakerSnapshot snapshot(String service) {
        CircuitBreaker cb = circuitBreakers.circuitBreaker(service);
        CircuitBreaker.Metrics metrics = cb.getMetrics();
        return new BreakerSnapshot(service, cb.getState().name(), metrics.getFailureRate(),
                metrics.getNumberOfBufferedCalls(), metrics.getNumberOfFailedCalls(),
                metrics.getNumberOfNotPermittedCalls());
    }

    /** @param failureRate percentage, -1 while the sliding window has too few calls */
    public record BreakerSnapshot(String service, String state, float failureRate, int bufferedCalls,
                                  int failedCalls, long notPermittedCalls) {
    }

    static boolean isTransient(Throwable t) {
        Throwable c = unwrap(t);
        return !(c instanceof FeignException.FeignClientException)
                && !(c instanceof CallNotPermittedException)
                && !(c instanceof ResponseStatusException);
    }

    static Throwable unwrap(Throwable t) {
        Throwable c = t;
        while ((c instanceof RemoteCallException || c instanceof CompletionException
                || c instanceof ExecutionException) && c.getCause() != null) {
            c = c.getCause();
        }
        return c;
    }

    static ResponseStatusException translate(String service, Throwable c) {
        if (c instanceof ResponseStatusException rse) {
            return rse;
        }
        if (c instanceof FeignException.NotFound) {
            return new ResponseStatusException(HttpStatus.NOT_FOUND, "Ressource introuvable dans " + service + ".");
        }
        if (c instanceof FeignException.Unauthorized || c instanceof FeignException.Forbidden) {
            return new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                    "Jeton refuse par " + service + " (401/403).");
        }
        if (c instanceof CallNotPermittedException) {
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Service " + service + " indisponible (circuit ouvert), reessayez plus tard.");
        }
        if (c instanceof TimeoutException) {
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Service " + service + " trop lent (delai depasse), reessayez plus tard.");
        }
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Service " + service + " indisponible, reessayez plus tard.");
    }

    static final class RemoteCallException extends RuntimeException {
        RemoteCallException(Throwable cause) {
            super(cause);
        }
    }
}
