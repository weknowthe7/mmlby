package com.aadhar_auth.config;

import com.aadhar_auth.interceptor.RestTemplateLoggingInterceptor;

import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.client.RestTemplate;

import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/*@Configuration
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
}*/


@Configuration
@EnableAsync
@EnableRetry
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplateTwo(RestTemplateBuilder builder) {

        // Create connection pool manager
        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setMaxConnTotal(40000)        // total connections
                        .setMaxConnPerRoute(20000)      // per route
                        .setConnectionTimeToLive(TimeValue.ofSeconds(120))
                        .setValidateAfterInactivity(TimeValue.ofSeconds(10))
                        .build();

        // Configure timeouts
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(60))         // connection timeout
                .setConnectionRequestTimeout(Timeout.ofSeconds(60)) // wait for connection from pool
                .setResponseTimeout(Timeout.ofSeconds(60))        // read timeout
                .build();

        // Build HttpClient
        CloseableHttpClient httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .evictExpiredConnections()
                .evictIdleConnections(TimeValue.ofSeconds(60))
                .build();

        // Create request factory with HttpClient
        HttpComponentsClientHttpRequestFactory factory =
                new HttpComponentsClientHttpRequestFactory(httpClient);

        // Buffering to allow multiple reads of the body (logging + service)
        BufferingClientHttpRequestFactory bufferingFactory =
                new BufferingClientHttpRequestFactory(factory);

        // Return RestTemplate with interceptor
        return builder
                .requestFactory(() -> bufferingFactory)
                .additionalInterceptors(new RestTemplateLoggingInterceptor())
                .build();
    }
}
