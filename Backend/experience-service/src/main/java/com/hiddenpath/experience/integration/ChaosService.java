package com.hiddenpath.experience.integration;

import com.hiddenpath.experience.entities.ChaosFault;
import com.hiddenpath.experience.repositories.ChaosFaultRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * DEMONSTRATION TOOL, off by default (chaos.enabled=false) and admin only: simulates the latency or the
 * failure of a dependency so that the retry, the circuit breaker and the degraded answers can be shown
 * live without stopping a container. Faults expire by themselves. They are stored in the database and
 * re-read every few seconds, so the two replicas behind the gateway behave the same way.
 */
@Service
public class ChaosService {

    public static final Set<String> SERVICES = Set.of(
            ExperienceIntegrationService.GUIDE_SERVICE, ExperienceIntegrationService.REPUTATION_SERVICE);
    static final int DEFAULT_DURATION_SECONDS = 120;
    static final long DEFAULT_LATENCY_MS = 5000;
    private static final Logger log = LoggerFactory.getLogger(ChaosService.class);

    private final boolean enabled;
    private final ChaosFaultRepository repository;
    private final long refreshNanos;
    private volatile Map<String, Fault> cache = Map.of();
    private volatile long cacheLoadedAt;

    public ChaosService(@Value("${chaos.enabled:false}") boolean enabled,
                        @Value("${chaos.refresh-ms:2000}") long refreshMs,
                        ChaosFaultRepository repository) {
        this.enabled = enabled;
        this.repository = repository;
        this.refreshNanos = Duration.ofMillis(refreshMs).toNanos();
        this.cacheLoadedAt = System.nanoTime() - this.refreshNanos - 1;
    }

    public enum Mode {
        NONE,
        LATENCY,
        FAILURE
    }

    @Schema(description = "Panne simulee demandee")
    public record ChaosRequest(
            @Schema(example = "user-reputation-service") @NotBlank String service,
            @NotNull Mode mode,
            @Schema(description = "Latence ajoutee en mode LATENCY", example = "5000") @Min(0) @Max(30000) Long latencyMs,
            @Schema(description = "Duree de la panne, 120 s par defaut", example = "60") @Min(1) @Max(600)
            Integer durationSeconds) {
    }

    @Schema(description = "Panne simulee active")
    public record Fault(String service, Mode mode, long latencyMs, Instant until) {

        boolean expired(Instant now) {
            return !now.isBefore(until);
        }
    }

    public boolean enabled() {
        return enabled;
    }

    public Fault inject(ChaosRequest request) {
        if (!enabled) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Mode chaos desactive : demarrez le service avec CHAOS_ENABLED=true (outil de demonstration).");
        }
        if (!SERVICES.contains(request.service())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Service inconnu : " + request.service() + ". Services possibles : " + SERVICES + ".");
        }
        if (request.mode() == Mode.NONE) {
            repository.deleteById(request.service());
            reload();
            log.warn("CHAOS : fin de la panne simulee de {}", request.service());
            return new Fault(request.service(), Mode.NONE, 0, Instant.now());
        }
        int seconds = request.durationSeconds() == null ? DEFAULT_DURATION_SECONDS : request.durationSeconds();
        long latency = request.latencyMs() == null ? DEFAULT_LATENCY_MS : request.latencyMs();
        ChaosFault row = new ChaosFault();
        row.setService(request.service());
        row.setMode(request.mode().name());
        row.setLatencyMs(request.mode() == Mode.LATENCY ? latency : 0);
        row.setUntil(Instant.now().plusSeconds(seconds));
        repository.save(row);
        reload();
        log.warn("CHAOS : {} simulee sur {} pendant {} s", request.mode(), request.service(), seconds);
        return toFault(row);
    }

    public void reset() {
        if (enabled) {
            repository.deleteAll();
            reload();
        }
    }

    public List<Fault> active() {
        return List.copyOf(faults().values());
    }

    /** Called by ResilientCaller just before the real remote call. Costs nothing when chaos is disabled. */
    public void apply(String service) {
        Fault fault = faults().get(service);
        if (fault == null || fault.expired(Instant.now())) {
            return;
        }
        if (fault.mode() == Mode.FAILURE) {
            throw new ChaosException(service + " : panne simulee (chaos)");
        }
        try {
            Thread.sleep(fault.latencyMs());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ChaosException(service + " : appel interrompu (delai depasse)");
        }
    }

    private Map<String, Fault> faults() {
        if (!enabled) {
            return Map.of();
        }
        if (System.nanoTime() - cacheLoadedAt > refreshNanos) {
            reload();
        }
        return cache;
    }

    private void reload() {
        cacheLoadedAt = System.nanoTime();
        try {
            Instant now = Instant.now();
            Map<String, Fault> loaded = new HashMap<>();
            for (ChaosFault row : repository.findAll()) {
                Fault fault = toFault(row);
                if (!fault.expired(now)) {
                    loaded.put(fault.service(), fault);
                }
            }
            cache = Map.copyOf(loaded);
        } catch (RuntimeException ex) {
            // the demo tool must never break a real call: keep the last known faults
            log.warn("CHAOS : lecture des pannes simulees impossible : {}", ex.getMessage());
        }
    }

    private static Fault toFault(ChaosFault row) {
        return new Fault(row.getService(), Mode.valueOf(row.getMode()), row.getLatencyMs(), row.getUntil());
    }

    /** Treated like any technical failure: retried, counted by the circuit breaker, translated to 503. */
    public static final class ChaosException extends RuntimeException {
        ChaosException(String message) {
            super(message);
        }
    }
}
