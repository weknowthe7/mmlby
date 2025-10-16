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
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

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


/*@Configuration
public class RestTemplateConfig {

    @Bean
    // Enables Spring Cloud LoadBalancer
    public RestTemplate restTemplateTwo(RestTemplateBuilder builder) {

        // Create a connection pool for concurrent users
        PoolingHttpClientConnectionManager connectionManager =
                new PoolingHttpClientConnectionManager();
        connectionManager.setMaxTotal(1000);          // total concurrent connections
        connectionManager.setDefaultMaxPerRoute(200); // per microservice route

        CloseableHttpClient httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .evictExpiredConnections()
                .evictIdleConnections(TimeValue.ofSeconds(30))
                .build();

        HttpComponentsClientHttpRequestFactory factory =
                new HttpComponentsClientHttpRequestFactory(httpClient);

        return builder
                .requestFactory(() -> factory)
                // You can still add interceptors/logging here if needed
                *//*.additionalInterceptors(new RestTemplateLoggingInterceptor())*//*
                .build();
    }
}*/
@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplateTwo(RestTemplateBuilder builder) {

        int cores = Runtime.getRuntime().availableProcessors();
        long maxMemoryMB = Runtime.getRuntime().maxMemory() / (1024 * 1024);
        int maxTotal = cores * 120;
        int perRoute = (int) (maxTotal * 0.75);

        System.out.printf(" HTTP Pool | Cores: %d | RAM: %d MB | MaxTotal: %d | PerRoute: %d%n",
                cores, maxMemoryMB, maxTotal, perRoute);

        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setMaxConnTotal(maxTotal)
                        .setMaxConnPerRoute(perRoute)
                        .setConnectionTimeToLive(TimeValue.ofSeconds(30))
                        .build();

        // Lower timeout values for faster failover
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(3))
                .setConnectionRequestTimeout(Timeout.ofSeconds(2))
                .setResponseTimeout(Timeout.ofSeconds(5))
                .build();

        CloseableHttpClient httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .evictExpiredConnections()
                .evictIdleConnections(TimeValue.ofSeconds(30))
                .build();

        HttpComponentsClientHttpRequestFactory factory =
                new HttpComponentsClientHttpRequestFactory(httpClient);

        RestTemplate restTemplate = new RestTemplate(factory);
        restTemplate.getInterceptors().add(new RestTemplateLoggingInterceptor());
        return restTemplate;
    }
}

