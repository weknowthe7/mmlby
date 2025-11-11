package com.aadhar_auth.service;


import io.netty.handler.timeout.ReadTimeoutException;
import io.netty.handler.timeout.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.util.retry.Retry;

import java.time.Duration;

@Slf4j
@Service
public class AsyncHttpXmlService {

    private final WebClient webClient;

    @Autowired
    public AsyncHttpXmlService(WebClient webClient) {
        this.webClient = webClient;
    }

        @Async("taskExecutor")
    public void postXmlAsync(String url, String requestBody, String actionLabel) {
        log.info("[ASYNC] Sending {} POST request to URL: {}", actionLabel, url);
        log.info("request body: {}", requestBody);
        webClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_XML)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(60)) // timeout if no response in 60s
                .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                        .filter(throwable ->
                            throwable instanceof ReadTimeoutException ||
                            throwable instanceof WebClientRequestException ||
                            throwable instanceof java.util.concurrent.TimeoutException
                        )
                        .doBeforeRetry(signal ->
                            log.warn("[ASYNC] Retrying {} (attempt {}) due to: {}",
                                actionLabel, signal.totalRetries() + 1, signal.failure().toString()))
                )
                .onErrorResume(ex -> {
                    // Graceful fallback on error - log and return empty Mono to consume error
                    log.error("[ASYNC] {} POST request failed after retries due to: {}", actionLabel, ex.toString());
                    return reactor.core.publisher.Mono.empty();
                })
                .subscribe(
                        response -> log.info("[ASYNC] {} response received successfully: {}", actionLabel, response),
                        error -> log.error("[ASYNC] Unexpected error in {} POST request: ", actionLabel, error)
                );
    }
}
