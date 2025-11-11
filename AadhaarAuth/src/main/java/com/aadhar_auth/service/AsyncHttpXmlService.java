package com.aadhar_auth.service;


import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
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

    //    @Async("taskExecutor")
    public void postXmlAsync(String url, String requestBody, String actionLabel) {
        log.info("[ASYNC] Sending {} POST request to URL: {}", actionLabel, url);
        log.info("request body: {}", requestBody);
        webClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_XML)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
//                .timeout(Duration.ofSeconds(30)) // fallback to webclient config timeout
                .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                        .filter(throwable ->
                                throwable instanceof java.util.concurrent.TimeoutException ||
                                        (throwable.getCause() != null && throwable.getCause() instanceof java.util.concurrent.TimeoutException) ||
                                        throwable instanceof WebClientRequestException ||
                                        throwable instanceof java.io.IOException
                        )
                        .doBeforeRetry(signal ->
                                log.warn("[ASYNC] Retrying {} (attempt {})", actionLabel, signal.totalRetries() + 1)
                        )
                )
                .onErrorResume(throwable -> {
                    // fallback: decide either to return empty or a sentinel response
                    log.error("[ASYNC] {} failed after retries. Returning fallback/empty. Cause: {}", actionLabel, throwable.toString());
                    return reactor.core.publisher.Mono.empty(); // or Mono.just("<fallback/>")
                })
                .subscribe(
                        response -> log.info("[ASYNC] {} response received successfully (len={}): {}", actionLabel, response != null ? response.length() : 0, response),
                        error -> log.error("[ASYNC] {} subscribe error", actionLabel, error)
                );
    }
}
