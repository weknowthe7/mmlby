package com.aadhar_auth.config;

import com.aadhar_auth.interceptor.RestTemplateLoggingInterceptor;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplateTwo(RestTemplateBuilder builder) {
        return builder
                // Set a request factory that buffers the response body.
                // This allows the response body to be read multiple times (once by the interceptor, once by the application).
                .requestFactory(() -> new BufferingClientHttpRequestFactory(new SimpleClientHttpRequestFactory()))
                // Add your custom logging interceptor
                .additionalInterceptors(new RestTemplateLoggingInterceptor())
                // Optional: Set connection and read timeouts
//                .setConnectTimeout(Duration.ofSeconds(30))
//                .setReadTimeout(Duration.ofSeconds(30))
                .build();
    }
}
