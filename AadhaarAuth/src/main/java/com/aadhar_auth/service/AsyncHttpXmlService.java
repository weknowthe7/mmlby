package com.aadhar_auth.service;


import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.concurrent.CompletableFuture;

@Service
@Slf4j
public class AsyncHttpXmlService {

    private final RestTemplate restTemplate;

    public AsyncHttpXmlService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Async("taskExecutor")
    public CompletableFuture<String> postXmlAsync(String url, String requestBody, String actionLabel) {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_XML);
            HttpEntity<String> requestEntity = new HttpEntity<>(requestBody, headers);

            log.info("[ASYNC] Sending {} request to URL: {}", actionLabel, url);
            String response = restTemplate.postForObject(url, requestEntity, String.class);
            log.info("[ASYNC] {} response received successfully.", actionLabel);
            return CompletableFuture.completedFuture(response);

        } catch (ResourceAccessException ex) {
            log.error("[ASYNC] Timeout or network error while calling {}: {}", actionLabel, ex.getMessage(), ex);
            return CompletableFuture.failedFuture(ex);

        } catch (Exception e) {
            log.error("[ASYNC] Unexpected error during {} call: {}", actionLabel, e.getMessage(), e);
            return CompletableFuture.failedFuture(e);
        }
    }
    @Async("taskExecutor")
    public CompletableFuture<String> getAsync(String url, String actionLabel) {
        try {
            log.info("[ASYNC] Sending {} GET request to URL: {}", actionLabel, url);
            String response = restTemplate.getForObject(url, String.class);
            log.info("[ASYNC] {} GET response received successfully.", actionLabel);
            return CompletableFuture.completedFuture(response);

        } catch (ResourceAccessException ex) {
            log.error("[ASYNC] Timeout or network error during {} GET call: {}", actionLabel, ex.getMessage(), ex);
            return CompletableFuture.failedFuture(ex);

        } catch (Exception e) {
            log.error("[ASYNC] Unexpected error during {} GET call: {}", actionLabel, e.getMessage(), e);
            return CompletableFuture.failedFuture(e);
        }
    }
}
