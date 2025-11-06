package com.aadhar_auth.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.Exceptions;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;

@Slf4j
@Service
@RequiredArgsConstructor
@EnableScheduling
public class AsyncHttpXmlService {

    private final WebClient webClient;
    // safe to be null if Micrometer not on classpath
    private final MeterRegistry meterRegistry;

    // ---- in-memory counters (thread-safe) ----
    private final Map<String, LongAdder> successByAction = new ConcurrentHashMap<>();
    private final Map<String, LongAdder> failureByAction = new ConcurrentHashMap<>();

    // ---- metric caches (avoid re-registering) ----
    private final Map<String, Counter> counterCache = new ConcurrentHashMap<>();
    private final Map<String, Timer> timerCache = new ConcurrentHashMap<>();
    private final Map<String, DistributionSummary> summaryCache = new ConcurrentHashMap<>();

    // ---- bulkhead (created after @Value set) ----
    private final AtomicReference<Semaphore> bulkheadRef = new AtomicReference<>();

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

    /** Max chars of response to log for debugging (avoid PII spam). */
    @Value("${aua.http.log-sample-chars:512}")
    private int logSampleChars;

    // ========= Lifecycle =========

    @PostConstruct
    void init() {
        int cores = Runtime.getRuntime().availableProcessors();
        int permits = (bulkheadPermits > 0)
                ? bulkheadPermits
                : Math.max(1, Math.min(cores * 100, 2000));

        Semaphore s = new Semaphore(permits);
        bulkheadRef.set(s);

        if (meterRegistry != null) {
            // Fixed gauge for configured permits (static)
            Gauge.builder("aua_bulkhead_permits_configured", () -> permits)
                    .description("Configured/initial bulkhead permits")
                    .register(meterRegistry);

            // Live gauges from the semaphore instance
            Gauge.builder("aua_bulkhead_available", s, Semaphore::availablePermits)
                    .description("Permits currently available")
                    .register(meterRegistry);

            Gauge.builder("aua_bulkhead_queue_length", s, Semaphore::getQueueLength)
                    .description("Number of threads waiting for a permit")
                    .register(meterRegistry);
        }

        log.info("[BULKHEAD] initialized with {} permits ({} cores, configured={})",
                permits, cores, bulkheadPermits);
    }

    @Scheduled(fixedRate = 60000)
    void adjustBulkheadDynamically() {
        Semaphore current = bulkheadRef.get();
        if (current == null) return;

        int cpuCores = Runtime.getRuntime().availableProcessors();
        int targetPermits = Math.min(cpuCores * 100, 2000);

        // Approximate current capacity incl. queued demand snapshot
        int currentCapacity = current.availablePermits() + current.getQueueLength();

        if (targetPermits > (int) (currentCapacity * 1.2)) { // grow threshold 20%
            int delta = targetPermits - currentCapacity;
            // Release delta additional permits
            for (int i = 0; i < delta; i++) current.release();
            log.info("[BULKHEAD] scaled up from {} → {} permits ({} cores)",
                    currentCapacity, targetPermits, cpuCores);
        }
    }

    private Semaphore bulkhead() {
        return Objects.requireNonNull(bulkheadRef.get());
    }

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

    /**
     * Non-blocking XML POST with bulkhead, timeout, retries, metrics and safe logging.
     * Returns the response body (possibly empty string) as Mono.
     */
    public Mono<String> postXml(String url, String requestBody, String actionLabel) {
    // ---- metric locals ----
    final long startNanos = System.nanoTime();
        final AtomicInteger statusRef = new AtomicInteger(-1);
        final AtomicReference<String> errorRef = new AtomicReference<>("none");
        final AtomicInteger bytesRef = new AtomicInteger(0);
        final AtomicInteger retriesRef = new AtomicInteger(0);

        return Mono.usingWhen(
                acquirePermit(actionLabel), // ensures release even on error/cancel
                permit -> {
                    log.debug("[HTTP/XML] {} REQUEST → {}\n{}", actionLabel, url, requestBody);

                    return webClient.post()
                            .uri(url)
                            .contentType(MediaType.APPLICATION_XML)
                            .bodyValue(requestBody)
                            .exchangeToMono((ClientResponse res) ->
                                    res.bodyToMono(String.class)
                                            .defaultIfEmpty("")
                                            .map(body -> {
                                                int st = res.statusCode().value();
                                                statusRef.set(st);
                                                int len = (body == null) ? 0 : body.length();
                                                bytesRef.set(len);
                                                return new HttpPayload(st, body == null ? "" : body);
                                    })
                            )
                            // total request timeout (each retry will have its own timeout window)
                            .timeout(Duration.ofSeconds(timeoutSeconds))
                            .retryWhen(
                                    Retry.fixedDelay(3, Duration.ofMillis(300))  // at most 1 retry for allowed errors
                                            .filter(this::isRetryable)
                                            .onRetryExhaustedThrow((spec, sig) -> sig.failure())
                            )
                            .doOnSubscribe(s -> log.info("[HTTP/XML] {} → {}", actionLabel, url))
                            .doOnNext(resp -> logResponse(actionLabel, resp))
                            .onErrorResume(WebClientResponseException.class, e -> {
                                // Map HTTP error responses to payload while keeping error metrics
                                statusRef.set(e.getRawStatusCode());
                                errorRef.set(rootName(e));
                                String body = e.getResponseBodyAsString();
                                bytesRef.set(body == null ? 0 : body.length());
                                log.warn("[HTTP/XML] {} http_error status={} sample={}",
                                        actionLabel, e.getRawStatusCode(), responseSample(body));
                                incFailure(actionLabel, "http_" + e.getRawStatusCode(), e.getRawStatusCode());
                                return Mono.just(new HttpPayload(e.getRawStatusCode(), body == null ? "" : body));
                            })
                            .doOnError(err -> handleError(actionLabel, errorRef, err))
                            .doOnSuccess(resp -> handleSuccess(actionLabel, resp))
                            .map(resp -> resp.body)
                            .doFinally(sig ->
                                    recordMetrics(actionLabel, startNanos, statusRef.get(),
                                            errorRef.get(), bytesRef.get(), retriesRef.get()));
                },
                // cleanup (always release)
                    permit -> Mono.fromRunnable(permit::release)
        );
    }

    /** MVC adapter if you ever need a future. */
    public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        return postXml(url, requestBody, actionLabel).toFuture();
    }

    // ========= Bulkhead helpers (usingWhen-compatible) =========

    private Mono<Permit> acquirePermit(String actionLabel) {
        Semaphore s = bulkhead();
        if (s.tryAcquire()) {
            recordBulkheadSnapshot(); // optional live observation point
            return Mono.just(new Permit(s));
        }

        // Hard drop (default)
        if (!bulkheadSoftRetry) {
            incFailure(actionLabel, "bulkhead_reject", null);
            recordBulkheadSnapshot();
            return Mono.error(new BulkheadFullException(actionLabel));
        }

        // Soft retry: tiny backoff 2x to smooth short spikes
        return Mono.defer(() -> {
                    if (s.tryAcquire()) {
                        recordBulkheadSnapshot();
                        return Mono.just(new Permit(s));
                    }
                    return Mono.<Permit>error(new BulkheadFullException(actionLabel));
                })
                .retryWhen(Retry.backoff(2, Duration.ofMillis(100))
                        .filter(ex -> Exceptions.unwrap(ex) instanceof BulkheadFullException))
                .onErrorResume(ex -> {
                    incFailure(actionLabel, "bulkhead_reject", null);
                    recordBulkheadSnapshot();
                    return Mono.error(ex);
                });
    }

    private void recordBulkheadSnapshot() {
        // Gauges reflect underlying object; no work needed here.
        // Left intentionally to keep a single place if you later add event meters.
    }

    private boolean isRetryable(Throwable ex) {
        Throwable root = Exceptions.unwrap(ex);
        // network/connect errors — allow 1 retry
        if (root instanceof WebClientRequestException) return true;

        // Netty TimeoutException or java.util.concurrent.TimeoutException: do NOT retry
        if (root instanceof io.netty.handler.timeout.TimeoutException) return false;
        if (root instanceof java.util.concurrent.TimeoutException) return false;

        // Optional: retry on 5xx/429 only
        if (root instanceof org.springframework.web.reactive.function.client.WebClientResponseException wcre) {
            int code = wcre.getStatusCode().value();
            return code == 429 || (code >= 500 && code < 600);
        }
        return false;
    }
    // ========= Metrics helpers =========

    private void incSuccess(String actionLabel, int status) {
        successByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            cachedCounter("aua_requests_total",
                    "action", actionLabel, "outcome", "success", "status", String.valueOf(status))
                    .increment();
        }
    }

    private void incFailure(String actionLabel, String reason, Integer statusOrNull) {
        failureByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            cachedCounter("aua_requests_total",
                    "action", actionLabel,
                    "outcome", "failure",
                    "reason", sanitize(reason),
                    "status", statusOrNull == null ? "NA" : String.valueOf(statusOrNull))
                    .increment();
        }
    }

    private void recordMetrics(String actionLabel,
                               long startNanos,
                               int status,
                               String error,
                               int bytes,
                               int retries) {
        if (meterRegistry == null) return;

        final long durMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        final boolean ok = status >= 200 && status < 300 && "none".equals(error);
        final String outcome = ok ? "success" : "failure";
        final String statusTag = status < 0 ? "NA" : Integer.toString(status);

        // 1) requests total
        cachedCounter("aua_http_requests_total",
                "action", actionLabel,
                "outcome", outcome,
                "status", statusTag,
                "error", error,
                "retries", Integer.toString(retries))
                .increment();

        // 2) latency timer
        cachedTimer("aua_http_latency",
                "action", actionLabel,
                "outcome", outcome,
                "status", statusTag,
                "error", error)
                .record(durMs, TimeUnit.MILLISECONDS);

        // 3) response bytes
        cachedSummary("aua_http_bytes",
                "action", actionLabel,
                "outcome", outcome,
                "status", statusTag)
                .record(bytes);
    }


    private Counter cachedCounter(String name, String... tags) {
        // Only called when meterRegistry != null
        final String key = name + "|" + String.join("|", tags);
        return counterCache.computeIfAbsent(key,
                k -> Counter.builder(name).tags(tags).register(meterRegistry));
    }

    private Timer cachedTimer(String name, String... tags) {
        // Only called when meterRegistry != null
        final String key = name + "|" + String.join("|", tags);
        return timerCache.computeIfAbsent(key,
                k -> Timer.builder(name)
                        .tags(tags)
                        .publishPercentileHistogram()
                        .register(meterRegistry));
    }

    private DistributionSummary cachedSummary(String name, String... tags) {
        // Only called when meterRegistry != null
        final String key = name + "|" + String.join("|", tags);
        return summaryCache.computeIfAbsent(key,
                k -> DistributionSummary.builder(name)
                        .tags(tags)
                        .register(meterRegistry));
    }

    private void logResponse(String actionLabel, HttpPayload resp) {
        if (resp == null || resp.body == null) return;
        String preview = responseSample(resp.body);
        log.info("[HTTP/XML] {} RESPONSE status={} bytes={} sample={}",
                actionLabel, resp.status, resp.body.length(), preview);
    }

    private void handleError(String actionLabel, AtomicReference<String> errorRef, Throwable err) {
        String rn = rootName(err);
        errorRef.set(rn);
        incFailure(actionLabel, rn, null);
        log.warn("[HTTP/XML] {} ✗ {} (no HTTP status)", actionLabel, err.toString());
    }

    private void handleSuccess(String actionLabel, HttpPayload resp) {
        if (resp != null && resp.status >= 200 && resp.status < 300) {
            incSuccess(actionLabel, resp.status);
            log.info("[HTTP/XML] {} ✓ status={} bytes={} sample={}",
                    actionLabel, resp.status, resp.body.length(), responseSample(resp.body));
        } else {
            Integer st = (resp == null) ? null : resp.status;
            String body = (resp == null) ? "" : resp.body;
            incFailure(actionLabel, (st == null ? "empty" : "http_" + st), st);
            log.warn("[HTTP/XML] {} http_failure status={} bytes={} sample={}",
                    actionLabel, (st == null ? "empty" : st), body.length(), responseSample(body));
        }
    }

    private Counter counter(String... tags) {
        // Kept for backward compatibility (unused now). Prefer cachedCounter().
        return cachedCounter("aua_requests_total", tags);
    }

    /**
     * Returns a truncated, mildly sanitized sample for logs to avoid flooding and reduce PII risk.
     * - Collapses whitespace
     * - Masks long digit runs (e.g., Aadhaar) except last 4 digits
     * - Truncates to configured length
     */
    private String responseSample(String body) {
        if (body == null) return "";
        String compact = body.replaceAll("\\s+", " ");
        // Mask any 8+ digit runs: keep last 4
        compact = compact.replaceAll("(\\d{4,}?)(\\d{4})", "****$2");
        if (compact.length() > logSampleChars) {
            return compact.substring(0, logSampleChars) + "…";
        }
        return compact;
    }

    private static String rootName(Throwable ex) {
        return Exceptions.unwrap(ex).getClass().getSimpleName();
    }

    private static String sanitize(String s) {
        if (s == null) return "unknown";
        String t = s.replaceAll("[\\r\\n\\t]", " ");
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    // ========= Logging helpers / internal payload =========

    private static final class Permit {
        private final Semaphore s;
        private Permit(Semaphore s) { this.s = s; }
        private void release() { this.s.release(); }
    }

    private record HttpPayload(int status, String body) {}

    public static class BulkheadFullException extends RuntimeException {
        public BulkheadFullException(String actionLabel) {
            super("[BULKHEAD] Too many concurrent " + actionLabel);
        }
    }
}
