package com.aadhar_auth.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.SocketTimeoutException;
import java.util.concurrent.CompletableFuture;

@Service
@Slf4j
public class AsyncHttpXmlServiceNew {

    @Qualifier("restTemplateTwo")
    private final RestTemplate restTemplate;

    public AsyncHttpXmlServiceNew(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Async("taskExecutor")
    @Retryable(
            value = {ResourceAccessException.class, SocketTimeoutException.class},
            maxAttempts = 4,
            backoff = @Backoff(delay = 500, multiplier = 2.0, maxDelay = 5000)
    )
    public void postXmlAsync(String url, String requestBody, String actionLabel) {
        log.info("[ASYNC] Sending {} POST to {}", actionLabel, url);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_XML);
        HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
        log.info("[ASYNC] {} response OK, status={}", actionLabel, response.getStatusCode());

        CompletableFuture.completedFuture(response.getBody());
    }

    @Recover
    public CompletableFuture<String> recover(Exception ex, String url, String requestBody, String actionLabel) {
        log.error("[ASYNC][RECOVER] {} failed after retries. url={} where reason is={}", actionLabel, url, ex.getMessage());
        return CompletableFuture.failedFuture(ex);
    }
}
