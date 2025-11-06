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
import org.springframework.web.client.RestTemplate;

@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplateTwo(RestTemplateBuilder builder) {

        // Create connection pool manager
        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        // TODO: Revert to 1000 if performance is not increasing in terms of resource utilisation
                        .setMaxConnTotal(400)        // total connections
                        .setMaxConnPerRoute(200)      // per route
                        .setConnectionTimeToLive(TimeValue.ofMinutes(2))
                        .build();

        // Configure timeouts
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(10))         // connection timeout
                .setConnectionRequestTimeout(Timeout.ofSeconds(10)) // wait for connection from pool
                .setResponseTimeout(Timeout.ofSeconds(10))        // read timeout
                .build();

        // Build HttpClient
        CloseableHttpClient httpClient = HttpClients.custom()
                .disableAutomaticRetries()                      // avoid duplicate posts
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .evictExpiredConnections()
                .evictIdleConnections(TimeValue.ofSeconds(30))
                .setKeepAliveStrategy((resp, ctx) -> TimeValue.ofSeconds(30))
                .disableAuthCaching()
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
