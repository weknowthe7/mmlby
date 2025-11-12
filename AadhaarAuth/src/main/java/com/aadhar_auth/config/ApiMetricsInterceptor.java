package com.aadhar_auth.config;

import io.micrometer.core.instrument.MeterRegistry;
import org.jetbrains.annotations.NotNull;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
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

        long start = System.currentTimeMillis();
        try {
            ClientHttpResponse response = execution.execute(request, body);
            long timeTaken = System.currentTimeMillis() - start;

            meterRegistry.timer("third_party_api_latency",
                            "url", request.getURI().toString(),
                            "method", request.getMethod().toString(),
                            "status", String.valueOf(response.getStatusCode().value()))
                    .record(timeTaken, TimeUnit.MILLISECONDS);

            meterRegistry.counter("third_party_api_call_count",
                            "url", request.getURI().toString(),
                            "method", request.getMethod().toString(),
                            "status", String.valueOf(response.getStatusCode().value()))
                    .increment();

            return response;

        } catch (Exception e) {
            meterRegistry.counter("third_party_api_failures_total",
                            "url", request.getURI().toString(),
                            "method", request.getMethod().toString())
                    .increment();
            throw e;
        }
    }
}
