package com.aadhar_auth.config;

import com.aadhar_auth.interceptor.RestTemplateLoggingInterceptor;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactoryBuilder;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.retry.annotation.EnableRetry;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.client.RestTemplate;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.security.KeyStore;
import java.security.SecureRandom;

import static com.aadhar_auth.config.LoadCertificates.loadCertificates;


@Configuration
@EnableAsync
@EnableRetry
public class RestTemplateConfig {


    @Bean
    @Primary
    public RestTemplate restTemplateTwo(RestTemplateBuilder builder) throws Exception {
    KeyStore trustStore = loadCertificates("JMENEW.cer", "uidai_authprod.cer");

    TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
    tmf.init(trustStore);

    SSLContext sslContext = SSLContext.getInstance("TLS");
    sslContext.init(null, tmf.getTrustManagers(), new SecureRandom());

    SSLConnectionSocketFactory sslSocketFactory = SSLConnectionSocketFactoryBuilder.create()
            .setSslContext(sslContext)
            .build();

        // Create connection pool manager
        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setSSLSocketFactory(sslSocketFactory)
                        .setMaxConnTotal(40000)        // total connections
                        .setMaxConnPerRoute(2000)      // per route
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
                .evictIdleConnections(TimeValue.ofSeconds(30))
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
