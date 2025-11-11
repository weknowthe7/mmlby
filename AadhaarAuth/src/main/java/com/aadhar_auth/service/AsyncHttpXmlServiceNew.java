/*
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
import org.springframework.retry.support.RetrySynchronizationManager;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
@Slf4j
public class AsyncHttpXmlServiceNew {

    private final RestTemplate restTemplate;

    public AsyncHttpXmlServiceNew(@Qualifier("restTemplateTwo") RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    */
/**
     * ✅ Async wrapper returning CompletableFuture
     *//*

    @Async("taskExecutor")
    public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        String correlationId = UUID.randomUUID().toString();

        log.info("[ASYNC][{}][{}] Queued async POST", actionLabel, correlationId);

        try {
            String response = postXmlSync(url, requestBody, actionLabel, correlationId);
            return CompletableFuture.completedFuture(response);
        } catch (Exception ex) {
            log.error("[ASYNC][{}][{}] Failed async POST: {}", actionLabel, correlationId, ex.getMessage(), ex);
            return CompletableFuture.failedFuture(ex);
        }
    }

    */
/**
     * ✅ Sync HTTP call, retryable with exponential backoff
     *//*

    @Retryable(
            value = {ResourceAccessException.class, java.net.SocketTimeoutException.class},
            maxAttempts = 4,
            backoff = @Backoff(delay = 500, multiplier = 2.0, maxDelay = 5000)
    )
    public String postXmlSync(String url, String requestBody, String actionLabel, String correlationId) {

        int attempt = RetrySynchronizationManager.getContext() != null
                ? RetrySynchronizationManager.getContext().getRetryCount() + 1
                : 1;

        long startTime = System.currentTimeMillis();

        log.info("[SYNC][{}][{}][ATTEMPT {}] Sending POST {}", actionLabel, correlationId, attempt, url);

        if (log.isDebugEnabled()) {
            log.debug("[SYNC][{}][{}] Request Body: {}", actionLabel, correlationId, requestBody);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_XML);
        HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response = restTemplate.postForEntity(url, entity, String.class);

        long timeTaken = System.currentTimeMillis() - startTime;

        log.info("[SYNC][{}][{}][SUCCESS] Status={}, TimeTaken={}ms",
                actionLabel, correlationId, response.getStatusCode(), timeTaken);

        if (log.isDebugEnabled()) {
            log.debug("[SYNC][{}][{}] Response Body={}", actionLabel, correlationId, response.getBody());
        }

        return response.getBody();
    }

    */
/**
     * ✅ Recovery method for retry exhaustion
     *//*

    @Recover
    public String recover(ResourceAccessException ex, String url, String requestBody, String actionLabel, String correlationId) {

        log.error("[RECOVER][{}][{}][FAILED] All retry attempts exhausted. {}",
                actionLabel, correlationId, ex.getMessage(), ex);

        throw new IllegalStateException("Remote AUA unavailable after retries", ex);
    }
}
*/
