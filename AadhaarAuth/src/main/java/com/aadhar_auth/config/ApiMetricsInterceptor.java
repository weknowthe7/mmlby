package com.aadhar_auth.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.jetbrains.annotations.NotNull;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Component
public class ApiMetricsInterceptor implements ClientHttpRequestInterceptor {

    private final MeterRegistry meterRegistry;

    public ApiMetricsInterceptor(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Override
    public @NotNull ClientHttpResponse intercept(@NotNull HttpRequest request,
                                                 byte @NotNull [] body,
                                                 @NotNull ClientHttpRequestExecution execution) throws IOException {

        final long start = System.currentTimeMillis();
        final URI uri = request.getURI();
        // normalize to path-only to avoid high-cardinality
        final String endpoint = (uri != null && uri.getPath() != null) ? uri.getPath() : "UNKNOWN";
        final String method = request.getMethod() != null ? request.getMethod().name() : "UNKNOWN";

        try {
            ClientHttpResponse response = execution.execute(request, body);
            final long timeTakenMs = System.currentTimeMillis() - start;
            final String status = String.valueOf(response.getStatusCode().value());

            // Timer (records in seconds internally)
            meterRegistry.timer("third_party_api_latency",
                            "client", "resttemplate",
                            "endpoint", endpoint,
                            "method", method,
                            "status", status)
                    .record(Duration.ofMillis(timeTakenMs));

            // Counter
            meterRegistry.counter("third_party_api_call_count",
                            "client", "resttemplate",
                            "endpoint", endpoint,
                            "method", method,
                            "status", status)
                    .increment();

            // treat >=400 as failure too (optional)
            if (response.getStatusCode().is4xxClientError() || response.getStatusCode().is5xxServerError()) {
                meterRegistry.counter("third_party_api_failures_total",
                                "client", "resttemplate",
                                "endpoint", endpoint,
                                "method", method,
                                "status", status)
                    .increment();
            }

            return response;

        } catch (Exception e) {
            final long timeTakenMs = System.currentTimeMillis() - start;
            // transport-level failure: record timer and failure with status ERR
            meterRegistry.timer("third_party_api_latency",
                            "client", "resttemplate",
                            "endpoint", endpoint,
                            "method", method,
                            "status", "ERR")
                    .record(Duration.ofMillis(timeTakenMs));

            meterRegistry.counter("third_party_api_failures_total",
                            "client", "resttemplate",
                            "endpoint", endpoint,
                            "method", method,
                            "status", "ERR")
                    .increment();

            throw e;
        }
    }
}
