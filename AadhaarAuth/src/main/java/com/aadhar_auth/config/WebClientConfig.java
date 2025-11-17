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
        return ExchangeFilterFunction.ofRequestProcessor(request -> {
                    // increment call counter on subscribe-time is handled in response pipeline below
                    return Mono.just(request);
                }).andThen(ExchangeFilterFunction.ofResponseProcessor(response -> Mono.just(response)))
                .andThen((request, next) -> {
                    final String endpoint = request.url().getPath();
                    final long start = System.currentTimeMillis();

                    meterRegistry.counter("third_party_api_call_count",
                            "client", "webclient",
                            "endpoint", endpoint,
                            "method", request.method().name()
                    ).increment();

                    return Mono.defer(() ->
                            next.exchange(request)
                                    .doOnError(e -> meterRegistry.counter("third_party_api_failures_total",
                                            "client", "webclient",
                                            "endpoint", endpoint,
                                            "method", request.method().name()).increment())
                                    .doFinally(sig -> {
                                        long timeMs = System.currentTimeMillis() - start;
                                        meterRegistry.timer("third_party_api_latency",
                                                "client", "webclient",
                                                "endpoint", endpoint,
                                                "method", request.method().name()).record(Duration.ofMillis(timeMs));
                                    })
                    );
                });
    }
}
