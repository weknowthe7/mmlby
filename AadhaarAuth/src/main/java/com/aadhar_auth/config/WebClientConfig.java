package com.aadhar_auth.config;

import io.micrometer.core.instrument.MeterRegistry;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;

@Configuration
public class WebClientConfig {

    private final MeterRegistry meterRegistry;

    public WebClientConfig(MeterRegistry meterRegistry) {
        this.meterRegistry = meterRegistry;
    }

    @Bean
    public WebClient webClient() {
        ConnectionProvider provider = ConnectionProvider.builder("aua-pool")
                .maxConnections(2000)
                .pendingAcquireTimeout(Duration.ofSeconds(45))
                .maxIdleTime(Duration.ofSeconds(20))
                .maxLifeTime(Duration.ofSeconds(60))
                .evictInBackground(Duration.ofSeconds(120))
                .build();

        HttpClient httpClient = HttpClient.create(provider)
                .responseTimeout(Duration.ofSeconds(30))
                .doOnConnected(conn ->
                        conn.addHandlerLast(new ReadTimeoutHandler(30))
                                .addHandlerLast(new WriteTimeoutHandler(30))
                );

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .filter(metricFilter())
                .build();
    }

    private ExchangeFilterFunction metricFilter() {
        return ExchangeFilterFunction.ofRequestProcessor(Mono::just)
                .andThen(ExchangeFilterFunction.ofResponseProcessor(Mono::just))
                .andThen((request, next) -> {
                    final String endpoint = request.url().getPath();
                    final String method = request.method().name();

                    meterRegistry.counter("third_party_api_call_count",
                            "client", "webclient",
                            "endpoint", endpoint,
                            "method", method
                    ).increment();

                    final long start = System.currentTimeMillis();
                    final AtomicReference<String> statusRef = new AtomicReference<>("UNKNOWN");

                    return Mono.defer(() ->
                            next.exchange(request)
                                    .doOnNext(response -> {
                                        int statusCode = response.statusCode().value();
                                        statusRef.set(String.valueOf(statusCode));
                                        if (statusCode >= 400) {
                                            meterRegistry.counter("third_party_api_failures_total",
                                                            "client", "webclient",
                                                            "endpoint", endpoint,
                                                            "method", method,
                                                            "status", String.valueOf(statusCode))
                                                    .increment();
                                        }
                                    })
                                    .doOnError(e -> {
                                        // set statusRef so timer is recorded with ERR rather than UNKNOWN
                                        statusRef.set("ERR");
                                        meterRegistry.counter("third_party_api_failures_total",
                                                        "client", "webclient",
                                                        "endpoint", endpoint,
                                                        "method", method,
                                                        "status", "ERR")
                                                .increment();
                                    })
                                    .doFinally(sig -> {
                                        long timeMs = System.currentTimeMillis() - start;
                                        String status = statusRef.get() == null ? "UNKNOWN" : statusRef.get();

                                        meterRegistry.timer("third_party_api_latency",
                                                "client", "webclient",
                                                "endpoint", endpoint,
                                                "method", method,
                                                "status", status
                                        ).record(Duration.ofMillis(timeMs));
                                    })
                    );
                });
    }
}
