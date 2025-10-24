package com.aadhar_auth.service;


import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import java.util.concurrent.CompletableFuture;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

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
    }


    @Async("taskExecutor")
    public CompletableFuture<String> verifyOtpAsyncRequest(String kuaUrl, String requestBody) {
        log.info("[ASYNC] Sending VERIFY OTP POST request to URL: {}", kuaUrl);
        log.info("Verify OTP Request Body: {}", requestBody);

        return webClient.post()
                .uri(kuaUrl)
                .contentType(MediaType.APPLICATION_XML)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(String.class)
                .doOnSuccess(resp -> log.info("[ASYNC] VERIFY OTP response received successfully."))
                .doOnError(err -> log.error("[ASYNC] Error during VERIFY OTP call: {}", err.getMessage(), err))
                .onErrorResume(WebClientResponseException.class, ex -> {
                    log.error("[ASYNC] HTTP error during VERIFY OTP: {} - {}", ex.getStatusCode(), ex.getResponseBodyAsString());
                    return Mono.error(ex);
                })
                .toFuture();
    }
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
