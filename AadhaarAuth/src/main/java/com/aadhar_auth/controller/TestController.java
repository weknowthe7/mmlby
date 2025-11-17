package com.aadhar_auth.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import org.springframework.web.reactive.function.client.WebClient;

@RestController
public class TestController {
    private final WebClient webClient;
    public TestController(WebClient webClient) { this.webClient = webClient; }

    @GetMapping("/debug/test-call")
    public Mono<String> testCall() {
        return webClient.get()
                .uri("https://httpbin.org/get")
                .retrieve()
                .bodyToMono(String.class)
                .map(b -> "ok")
                .onErrorReturn("error");
    }

    @GetMapping("/debug/test-call-bad-host")
    public Mono<String> testCallBadHost() {
        return webClient.get()
                .uri("https://nonexist-host-xyz.invalid/path")
                .retrieve()
                .bodyToMono(String.class)
                .map(b -> "ok")
                .onErrorReturn("error");
    }

    @GetMapping("/debug/test-call-500")
    public Mono<String> testCall500() {
        return webClient.get()
                .uri("https://httpbin.org/status/500")
                .retrieve()
                .bodyToMono(String.class)
                .map(b -> "ok")
                .onErrorReturn("error");
    }

}
