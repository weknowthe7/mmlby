package com.aadhar_auth.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.netty.handler.timeout.TimeoutException;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;

@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncHttpXmlService {

    private final WebClient webClient;
    private final MeterRegistry meterRegistry; // can be null if micrometer not present

    // ---- Tunables (externalized) ----
    @Value("${aua.http.timeout-seconds:12}")
    private int timeoutSeconds;

    @Value("${aua.http.max-retries:3}")
    private int maxRetries;

    /** If true, rejected bulkhead attempts do a tiny backoff+retry to smooth spikes. */
    @Value("${aua.bulkhead.soft-retry:false}")
    private boolean bulkheadSoftRetry;

    /** Initial permits (align with reactor.netty.pool.maxConnections). */
    @Value("${aua.bulkhead.permits:200}")
    private int bulkheadPermits;

    // ---- in-memory counters (thread-safe) ----
    private final Map<String, LongAdder> successByAction = new ConcurrentHashMap<>();
    private final Map<String, LongAdder> failureByAction = new ConcurrentHashMap<>();

    // We need a custom initializer for bulkhead to honor @Value after construction.
    private final AtomicReference<Semaphore> bulkheadRef = new AtomicReference<>();

    @jakarta.annotation.PostConstruct
    void init() {
        int permits = Math.max(1, bulkheadPermits);
        bulkheadRef.set(new Semaphore(permits, true));
        log.info("[BULKHEAD] initialized with {} permits", permits);
    }
    private Semaphore bulkhead() { return Objects.requireNonNull(bulkheadRef.get()); }
    // ========= Public counters used by controller =========
    public long getSuccessCount(String actionLabel) {
        LongAdder a = successByAction.get(actionLabel);
        return a == null ? 0L : a.sum();
    }
    public long getFailureCount(String actionLabel) {
        LongAdder a = failureByAction.get(actionLabel);
        return a == null ? 0L : a.sum();
    }

    // ========= Main non-blocking API =========
    public Mono<String> postXml(String url, String requestBody, String actionLabel) {
        return acquirePermit(actionLabel)
                .flatMap(ignored ->
                        webClient.post()
                                .uri(url)
                                .contentType(MediaType.APPLICATION_XML)
                                .bodyValue(requestBody)
                                .exchangeToMono((ClientResponse res) ->
                                        res.bodyToMono(String.class)
                                                .defaultIfEmpty("")
                                                .map(body -> new HttpPayload(res.statusCode().value(), body))
                                )
                )
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(500))
                        .filter(this::isRetryable)
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure())
                )
                .doOnSubscribe(s -> log.info("[HTTP/XML] {} → {}", actionLabel, url))
                .doOnSuccess(resp -> {
                    if (resp.status >= 200 && resp.status < 300) {
                        incSuccess(actionLabel, resp.status);
                        log.info("[HTTP/XML] {} ✓ status={} bytes={}", actionLabel, resp.status, resp.body.length());
                    } else {
                        incFailure(actionLabel, "http_" + resp.status, resp.status);
                        log.warn("[HTTP/XML] {} http_failure status={} bytes={}", actionLabel, resp.status, resp.body.length());
                    }
                })
                .doOnError(err -> {
                    incFailure(actionLabel, rootName(err), null);
                    log.warn("[HTTP/XML] {} ✗ {}", actionLabel, err.toString());
                })
                .map(resp -> resp.body)
                .doFinally(sig -> releasePermit());
    }

    /** MVC adapter if you ever need a future. */
    public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        return postXml(url, requestBody, actionLabel).toFuture();
    }

    // ========= Bulkhead helpers =========
    private Mono<Void> acquirePermit(String actionLabel) {
        Semaphore s = bulkhead();
        if (s.tryAcquire()) return Mono.empty();

        // Hard drop (default)
        if (!bulkheadSoftRetry) {
            incFailure(actionLabel, "bulkhead_reject", null);
            return Mono.error(new BulkheadFullException(actionLabel));
        }

        // Soft retry: tiny backoff 2x to smooth short spikes
        return Mono.defer(() -> {
                    if (s.tryAcquire()) return Mono.<Void>empty();
                    return Mono.error(new BulkheadFullException(actionLabel));
                })
                .retryWhen(Retry.backoff(2, Duration.ofMillis(100))
                        .filter(ex -> Exceptions.unwrap(ex) instanceof BulkheadFullException))
                .onErrorResume(ex -> {
                    incFailure(actionLabel, "bulkhead_reject", null);
                    return Mono.error(ex);
                });
    }

    private void releasePermit() {
        Semaphore s = bulkhead();
        // guard against double-release in rare cancellation races
        if (s != null) s.release();
    }

    // ========= Retry classifier =========
    private boolean isRetryable(Throwable ex) {
        Throwable root = Exceptions.unwrap(ex);
        return (root instanceof java.util.concurrent.TimeoutException)
                || (root instanceof TimeoutException) // Netty
                || (root instanceof WebClientRequestException);
    }

    private static String rootName(Throwable ex) {
        return Exceptions.unwrap(ex).getClass().getSimpleName();
    }

    // ========= Metrics helpers =========
    private void incSuccess(String actionLabel, int status) {
        successByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            counter("aua_requests_total", "action", actionLabel, "outcome", "success", "status", String.valueOf(status))
                    .increment();
        }
    }

    private void incFailure(String actionLabel, String reason, Integer statusOrNull) {
        failureByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            counter("aua_requests_total",
                    "action", actionLabel,
                    "outcome", "failure",
                    "reason", sanitize(reason),
                    "status", statusOrNull == null ? "NA" : String.valueOf(statusOrNull))
                    .increment();
        }
    }

    private Counter counter(String name, String... tags) {
        return Counter.builder(name).tags(tags).register(meterRegistry);
    }

    private static String sanitize(String s) {
        if (s == null) return "unknown";
        String t = s.replaceAll("[\\r\\n\\t]", " ");
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    private record HttpPayload(int status, String body) {}

    public static class BulkheadFullException extends RuntimeException {
        public BulkheadFullException(String actionLabel) {
            super("[BULKHEAD] Too many concurrent " + actionLabel);
        }
    }
}
