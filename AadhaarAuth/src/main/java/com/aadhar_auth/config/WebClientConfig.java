package com.aadhar_auth.config;


import io.micrometer.core.instrument.MeterRegistry;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;
import reactor.netty.transport.logging.AdvancedByteBufFormat;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Configuration
public class WebClientConfig {

//    @Bean
//    public WebClient webClient(WebClient.Builder builder) {
//            return builder.build();
//        }

    @Autowired
    private MeterRegistry meterRegistry;

    @Bean
    public WebClient webClient() {
        ConnectionProvider provider = ConnectionProvider.builder("aua-pool")
                .maxConnections(2000)  // CRITICAL - increase from default 500
                .pendingAcquireTimeout(Duration.ofSeconds(45))
                .maxIdleTime(Duration.ofSeconds(20))
                .maxLifeTime(Duration.ofSeconds(60))              // Add this
                .evictInBackground(Duration.ofSeconds(120))
                .build();

        HttpClient httpClient = HttpClient.create(provider)
                .responseTimeout(Duration.ofSeconds(30))
                .doOnConnected(conn ->                            // Add this
                        conn.addHandlerLast(new ReadTimeoutHandler(30))
                                .addHandlerLast(new WriteTimeoutHandler(30))
                ).wiretap("reactor.netty.http.client", // optional
                        io.netty.handler.logging.LogLevel.DEBUG,
                        AdvancedByteBufFormat.TEXTUAL
                );

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .filter((request, next) -> {

                    meterRegistry.counter(
                            "third_party_api_call_count",
                            "client", "webclient",
                            "url", request.url().toString(),
                            "method", request.method().name()
                    ).increment();

                    long start = System.currentTimeMillis();

                    return next.exchange(request)
                            .doOnNext(response -> {
                                meterRegistry.timer(
                                        "third_party_api_latency",
                                        "client", "webclient",
                                        "url", request.url().toString(),
                                        "method", request.method().name(),
                                        "status", String.valueOf(response.statusCode().value())
                                ).record(System.currentTimeMillis() - start, TimeUnit.MILLISECONDS);
                            })
                            .doOnError(e -> {
                                meterRegistry.counter(
                                        "third_party_api_failures_total",
                                        "client", "webclient",
                                        "url", request.url().toString(),
                                        "method", request.method().name()
                                ).increment();
                            });
                })

                .build();
    }

}
