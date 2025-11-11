package com.aadhar_auth.config;

import com.aadhar_auth.interceptor.RestTemplateLoggingInterceptor;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactory;
import org.apache.hc.client5.http.ssl.SSLConnectionSocketFactoryBuilder;
import org.apache.hc.core5.ssl.SSLContextBuilder;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import javax.net.ssl.SSLContext;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;

@Configuration
public class RestTemplateConfig {

    @Bean
    public RestTemplate restTemplateTwo(RestTemplateBuilder builder) throws Exception {

        // ✅ Load CER file from classpath
        ClassPathResource certResource = new ClassPathResource("uidai_authprod.cer");
        InputStream certStream = certResource.getInputStream();

        // Convert .cer → X509Certificate → KeyStore
        CertificateFactory certificateFactory = CertificateFactory.getInstance("X.509");
        X509Certificate x509cert = (X509Certificate) certificateFactory.generateCertificate(certStream);

        KeyStore trustStore = KeyStore.getInstance(KeyStore.getDefaultType());
        trustStore.load(null, null);  // initialize empty keystore
        trustStore.setCertificateEntry("uidai", x509cert);

        SSLContextBuilder sslContextBuilder = SSLContextBuilder.create()
                .loadTrustMaterial(trustStore, null);
        SSLContext sslContext = sslContextBuilder.build();

        SSLConnectionSocketFactory sslSocketFactory =
                SSLConnectionSocketFactoryBuilder.create()
                        .setSslContext(sslContext)
                        .build();

        // ✅ Pooling connection manager with SSL support
        PoolingHttpClientConnectionManager connectionManager =
                PoolingHttpClientConnectionManagerBuilder.create()
                        .setSSLSocketFactory(sslSocketFactory)
                        .setMaxConnTotal(1000)
                        .setMaxConnPerRoute(200)
                        .setConnectionTimeToLive(TimeValue.ofSeconds(30))
                        .build();

        // ✅ Timeouts
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.ofSeconds(10))
                .setConnectionRequestTimeout(Timeout.ofSeconds(10))
                .setResponseTimeout(Timeout.ofSeconds(30))
                .build();

        // ✅ Build Apache HttpClient 5
        CloseableHttpClient httpClient = HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .evictIdleConnections(TimeValue.ofSeconds(30))
                .evictExpiredConnections()
                .build();

        // ✅ Wrap it in RestTemplate
        BufferingClientHttpRequestFactory bufferingRequestFactory =
                new BufferingClientHttpRequestFactory(
                        new HttpComponentsClientHttpRequestFactory(httpClient)
                );

        return builder
                .requestFactory(() -> bufferingRequestFactory)
                .additionalInterceptors(new RestTemplateLoggingInterceptor())
                .setConnectTimeout(Duration.ofSeconds(10))
               // .setReadTimeout(Duration.ofSeconds(30))
                .build();
    }
}
