package com.aadhar_auth.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.netty.handler.timeout.TimeoutException;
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

        bulkheadRef.set(new Semaphore(permits, true));

        if (meterRegistry != null) {
            Gauge.builder("aua_bulkhead_permits", permits, Number::intValue)
                    .description("Current number of bulkhead permits")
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
        int currentPermits = current.availablePermits() + current.getQueueLength();

        if (targetPermits > currentPermits * 1.2) { // grow threshold
            int delta = targetPermits - currentPermits;
            for (int i = 0; i < delta; i++) current.release();
            log.info("[BULKHEAD] scaled up from {} → {} permits ({} cores)",
                    currentPermits, targetPermits, cpuCores);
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
                                                bytesRef.set(body == null ? 0 : body.length());
                                                return new HttpPayload(st, body);
                                            })
                            )
                            // ensure downstream never sees null
                            .switchIfEmpty(Mono.fromSupplier(() -> {
                                statusRef.set(204);
                                return new HttpPayload(204, "");
                            }))
                            // on timeout, substitute a 504 payload
                            .timeout(
                                    Duration.ofSeconds(timeoutSeconds),
                                    Mono.fromSupplier(() -> {
                                statusRef.set(504);
                                errorRef.set("TimeoutException");
                                return new HttpPayload(504, "Request Timeout!");
                                    })
                            )
                            .retryWhen(Retry.backoff(maxRetries, Duration.ofMillis(500))
                                    .filter(this::isRetryable)
                                    .doBeforeRetry(sig -> retriesRef.incrementAndGet())
                                    .onRetryExhaustedThrow((spec, signal) -> signal.failure())
                            )
                            .doOnSubscribe(s -> log.info("[HTTP/XML] {} → {}", actionLabel, url))
                            // Log incoming response safely
                            .doOnNext(resp -> {
                                if (resp != null && resp.body != null) {
                                    String bodyPreview = resp.body.length() > 1500
                                            ? resp.body.substring(0, 1500) + "..."
                                            : resp.body;
                                    log.info("[HTTP/XML] {} RESPONSE ({} bytes):\n{}",
                                            actionLabel, resp.body.length(), bodyPreview);
                                }
                            })
                            .doOnError(err -> {
                                errorRef.set(rootName(err));
                                // legacy counters for compatibility
                                incFailure(actionLabel, rootName(err), null);
                                log.warn("[HTTP/XML] {} ✗ {} (no HTTP status)", actionLabel, err.toString());
                            })
                            .doOnSuccess(resp -> {
                                // success path including non-2xx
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
                            })
                            .map(resp -> resp.body)
                            .doFinally(sig -> {
                                // ---- single place to publish metrics ----
                                final long durMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
                                final String statusTag = statusRef.get() < 0 ? "NA" : Integer.toString(statusRef.get());
                                final boolean ok = statusRef.get() >= 200 && statusRef.get() < 300 && "none".equals(errorRef.get());
                                final String outcome = ok ? "success" : "failure";

                                if (meterRegistry != null) {
                                // 1) requests counter
                                    Counter.builder("aua_http_requests_total")
                                            .tag("action", actionLabel)
                                            .tag("outcome", outcome)
                                            .tag("status", statusTag)
                                            .tag("error", errorRef.get())
                                            .tag("retries", Integer.toString(retriesRef.get()))
                                            .register(meterRegistry)
                                            .increment();

                                    // 2) latency timer
                                    Timer.builder("aua_http_latency")
                                            .tag("action", actionLabel)
                                            .tag("outcome", outcome)
                                            .tag("status", statusTag)
                                            .tag("error", errorRef.get())
                                            .publishPercentileHistogram()
                                            .register(meterRegistry)
                                            .record(durMs, TimeUnit.MILLISECONDS);

                                    // 3) response bytes (optional)
                                    DistributionSummary.builder("aua_http_bytes")
                                            .tag("action", actionLabel)
                                            .tag("outcome", outcome)
                                            .tag("status", statusTag)
                                            .register(meterRegistry)
                                            .record(bytesRef.get());
                                }
                            });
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
            return Mono.just(new Permit(s));
        }

        // Hard drop (default)
        if (!bulkheadSoftRetry) {
            incFailure(actionLabel, "bulkhead_reject", null);
            return Mono.error(new BulkheadFullException(actionLabel));
        }

        // Soft retry: tiny backoff 2x to smooth short spikes
        return Mono.defer(() -> {
                    if (s.tryAcquire()) return Mono.just(new Permit(s));
                    return Mono.<Permit>error(new BulkheadFullException(actionLabel));
                })
                .retryWhen(Retry.backoff(2, Duration.ofMillis(100))
                        .filter(ex -> Exceptions.unwrap(ex) instanceof BulkheadFullException))
                .onErrorResume(ex -> {
                    incFailure(actionLabel, "bulkhead_reject", null);
                    return Mono.error(ex);
                });
    }

    private boolean isRetryable(Throwable ex) {
        Throwable root = Exceptions.unwrap(ex);
        return (root instanceof java.util.concurrent.TimeoutException)
                || (root instanceof TimeoutException) // Netty
                || (root instanceof WebClientRequestException);
    }

    // ========= Metrics helpers =========

    private void incSuccess(String actionLabel, int status) {
        successByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            counter("action", actionLabel, "outcome", "success", "status", String.valueOf(status))
                    .increment();
        }
    }

    private void incFailure(String actionLabel, String reason, Integer statusOrNull) {
        failureByAction.computeIfAbsent(actionLabel, k -> new LongAdder()).increment();
        if (meterRegistry != null) {
            counter("action", actionLabel,
                    "outcome", "failure",
                    "reason", sanitize(reason),
                    "status", statusOrNull == null ? "NA" : String.valueOf(statusOrNull))
                    .increment();
        }
    }

    private Counter counter(String... tags) {
        return Counter.builder("aua_requests_total").tags(tags).register(meterRegistry);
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
