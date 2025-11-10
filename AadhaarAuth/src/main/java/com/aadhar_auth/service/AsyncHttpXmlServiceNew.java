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

import java.util.concurrent.CompletableFuture;

@Service
@Slf4j
public class AsyncHttpXmlServiceNew {

    @Qualifier("restTemplateTwo")
    private final RestTemplate restTemplate;

    public AsyncHttpXmlServiceNew(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    // async wrapper - runs in executor defined by @Async
    @Async("taskExecutor")
    public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        try {
            // call the retryable synchronous method
            String body = postXmlSync(url, requestBody, actionLabel);
            return CompletableFuture.completedFuture(body);
        } catch (Exception ex) {
            // ensure CompletableFuture reflects failure
            return CompletableFuture.failedFuture(ex);
        }
    }

    // synchronous, retryable method (Spring Retry works reliably on sync method)
    @Retryable(
        value = {ResourceAccessException.class, java.net.SocketTimeoutException.class},
            maxAttempts = 4,
            backoff = @Backoff(delay = 500, multiplier = 2.0, maxDelay = 5000)
    )
    public String postXmlSync(String url, String requestBody, String actionLabel) {
        log.info("[SYNC][{}] Sending POST to {}", actionLabel, url);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_XML);
        HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);
        log.info("[SYNC][{}] response status={}", actionLabel, response.getStatusCode());
        return response.getBody();
    }

    // Recovery method for retries - signature: exception type first, then original args
    @Recover
    public String recover(ResourceAccessException ex, String url, String requestBody, String actionLabel) {
        log.error("[RECOVER][{}] Failed to POST to {} after retries. cause={}", actionLabel, url, ex.getMessage(), ex);
        // return a failure marker or throw a custom exception (choose what your flow expects)
        throw new IllegalStateException("Remote AUA unavailable", ex);
        // or: return null; // but ensure callers handle null
    }
}
