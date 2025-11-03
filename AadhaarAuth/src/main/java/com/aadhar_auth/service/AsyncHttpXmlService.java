package com.aadhar_auth.service;


import io.netty.handler.timeout.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class AsyncHttpXmlService {

    private final WebClient webClient;

    @Autowired
    public AsyncHttpXmlService(WebClient webClient) {
        this.webClient = webClient;
    }



    @Async("taskExecutor")
    public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        log.info("[ASYNC] Sending {} POST request to URL: {}", actionLabel, url);

        return webClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_XML)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(30)) // adjust timeout
                .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                        .filter(ex -> ex instanceof TimeoutException || ex instanceof WebClientRequestException)
                        .doBeforeRetry(sig ->
                                log.warn("[ASYNC] Retrying {} (attempt {})", actionLabel, sig.totalRetries() + 1)))
                .onErrorResume(ex -> {
                    log.error("[ASYNC] {} failed: {}", actionLabel, ex.getMessage());
                    return Mono.just("<error>Timeout or network error</error>");
                })
                .toFuture(); // <-- returns CompletableFuture<String>
    }


    //    @Async("taskExecutor")
/*    public void postXmlAsync(String url, String requestBody, String actionLabel) {
        log.info("[ASYNC] Sending {} POST request to URL: {}", actionLabel, url);
        log.info("request body: {}",requestBody);
        webClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_XML)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .timeout(Duration.ofSeconds(10))
                .retryWhen(Retry.backoff(3, Duration.ofMillis(500))
                        .filter(throwable -> throwable instanceof TimeoutException
                                || throwable instanceof WebClientRequestException)
                        .doBeforeRetry(signal ->
                                log.warn("[ASYNC] Retrying {} (attempt {})", actionLabel, signal.totalRetries() + 1)))
                .subscribe(

                        response -> {
                            // Success handler - runs on Reactor thread
                            log.info("[ASYNC] {} response received successfully.", response);

                        },
                        error -> {
                            // Error handler
                            log.error("AUA OTP failed", error);
                        }
                );
//                .doOnSuccess(resp -> log.info("[ASYNC] {} response received successfully.", actionLabel))
//                .doOnError(err -> log.error("[ASYNC] Error during {} call: {}", actionLabel, err.getMessage(), err));

//                .onErrorResume(WebClientResponseException.class, ex -> {
//                    log.error("[ASYNC] HTTP error during {}: {} - {}", actionLabel, ex.getStatusCode(), ex.getResponseBodyAsString());
//                    return Mono.error(ex);
//                })
//                .toFuture();
    }*/
  /*  public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        log.info("[ASYNC] Sending {} POST request to URL: {}", actionLabel, url);
         log.info("request body: {}",requestBody);
        return webClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_XML)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .doOnSuccess(resp -> log.info("[ASYNC] {} response received successfully.", actionLabel))
                .doOnError(err -> log.error("[ASYNC] Error during {} call: {}", actionLabel, err.getMessage(), err))
                .onErrorResume(WebClientResponseException.class, ex -> {
                    log.error("[ASYNC] HTTP error during {}: {} - {}", actionLabel, ex.getStatusCode(), ex.getResponseBodyAsString());
                    return Mono.error(ex);
                })
                .toFuture();
    }*/

   /* @Async("taskExecutor")
    public String getAsync(String url, String actionLabel) {
        log.info("[ASYNC] Sending {} GET request to URL: {}", actionLabel, url);

        return webClient.get()
                .uri(url)
                .retrieve()
                .bodyToMono(String.class)
                .doOnSuccess(resp -> log.info("[ASYNC] {} GET response received successfully.", actionLabel))
                .doOnError(err -> log.error("[ASYNC] Error during {} GET call: {}", actionLabel, err.getMessage(), err))
                .toFuture();
    }*/
}
