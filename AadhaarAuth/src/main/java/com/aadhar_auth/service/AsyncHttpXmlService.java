package com.aadhar_auth.service;

import io.micrometer.core.instrument.MeterRegistry;
import io.netty.handler.timeout.TimeoutException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.LongAdder;

@Slf4j
@Service
@RequiredArgsConstructor
public class AsyncHttpXmlService {

    private final WebClient webClient;

    // --- simple bulkhead to limit concurrency ---
    private final Semaphore bulkhead = new Semaphore(50, true);

    // --- optional Micrometer ---
    private final MeterRegistry meterRegistry; // can be null if you don't use micrometer

    // --- in-memory counters (thread-safe, per actionLabel + outcome) ---
    private final Map<String, LongAdder> successByAction = new ConcurrentHashMap<>();
    private final Map<String, LongAdder> failureByAction = new ConcurrentHashMap<>();

    /** Public accessors if you want to read in tests/admin endpoints */
    public long getSuccessCount(String actionLabel) {
        LongAdder a = successByAction.get(actionLabel);
        return a == null ? 0L : a.sum();
    }
    public long getFailureCount(String actionLabel) {
        LongAdder a = failureByAction.get(actionLabel);
        return a == null ? 0L : a.sum();
    }

    // ---- helpers ----

    private void incSuccess(String actionLabel, int status) {
        successByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            // aua_requests_total{action="AUA SEND OTP", outcome="success", status="200"} 1
            meterRegistry.counter(
                    "aua_requests_total",
                    "action", actionLabel,
                    "outcome", "success",
                    "status", String.valueOf(status)
            ).increment();
        }
    }

    private void incFailure(String actionLabel, String reason, Integer statusOrNull) {
        failureByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            meterRegistry.counter(
                    "aua_requests_total",
                    "action", actionLabel,
                    "outcome", "failure",
                    "reason", sanitize(reason),
                    "status", statusOrNull == null ? "NA" : String.valueOf(statusOrNull)
            ).increment();
        }
    }

    private static String sanitize(String s) {
        if (s == null) return "unknown";
        // keep it short for label cardinality
        String t = s.replaceAll("[\\r\\n\\t]", " ");
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    // ---- main API: reactive Mono ----

    public Mono<String> postXml(String url, String requestBody, String actionLabel) {
        return Mono.fromCallable(() -> {
                    if (!bulkhead.tryAcquire()) {
                        throw new IllegalStateException("[BULKHEAD] Too many concurrent " + actionLabel);
                    }
                    return requestBody;
                })
                .publishOn(Schedulers.boundedElastic())
                .flatMap(body ->
                        webClient.post()
                                .uri(url)
                                .contentType(MediaType.APPLICATION_XML)
                                .bodyValue(body)
                                // use exchangeToMono so we can read status code for metrics
                                .exchangeToMono((ClientResponse res) ->
                                        res.bodyToMono(String.class)
                                                .defaultIfEmpty("") // avoid null
                                                .map(payload -> new HttpPayload(res.statusCode().value(), payload))
                                )
                )
                .timeout(Duration.ofSeconds(10))
                .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                        .filter(ex -> ex instanceof TimeoutException || ex instanceof WebClientRequestException)
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure())
                )
                .doOnSubscribe(sub -> log.info("[HTTP/XML] {} → {}", actionLabel, url))
                .doOnSuccess(resp -> {
                    // resp.status is HTTP status from the server
                    if (resp.status >= 200 && resp.status < 300) {
                        incSuccess(actionLabel, resp.status);
                        log.info("[HTTP/XML] {} ✓ status={} bytes={}", actionLabel, resp.status, resp.body.length());
                    } else {
                        incFailure(actionLabel, "http_" + resp.status, resp.status);
                        log.warn("[HTTP/XML] {} http_failure status={} bytes={}", actionLabel, resp.status, resp.body.length());
                    }
                })
                .doOnError(err -> {
                    // networking/timeout errors come here (no HTTP status)
                    incFailure(actionLabel, err.getClass().getSimpleName(), null);
                    log.error("[HTTP/XML] {} ✗ {}", actionLabel, err.toString());
                })
                .map(resp -> resp.body) // return just the body to callers
                .doFinally(sig -> bulkhead.release());
    }

    /** Adapter for MVC callers */
    public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        return postXml(url, requestBody, actionLabel).toFuture();
    }

    private record HttpPayload(int status, String body) {}
}
