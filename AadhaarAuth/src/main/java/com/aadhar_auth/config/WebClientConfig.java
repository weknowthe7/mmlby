package com.aadhar_auth.config;


import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import javax.net.ssl.TrustManagerFactory;
import java.security.KeyStore;
import java.time.Duration;

import static com.aadhar_auth.config.LoadCertificates.loadCertificates;

@Configuration
public class WebClientConfig {


    private SslContext createSslContext() throws Exception {
        KeyStore trustStore = loadCertificates("uidai_authprod.cer", "JMENEW.cer");

        TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(trustStore);

        return SslContextBuilder.forClient()
                .trustManager(tmf)
                .build();
    }

    @Bean
    public WebClient webClient() throws Exception {
        ConnectionProvider provider = ConnectionProvider.builder("aua-pool")
                .maxConnections(20000)  // CRITICAL - increase from default 500
                .pendingAcquireTimeout(Duration.ofSeconds(60))
                .maxIdleTime(Duration.ofSeconds(20))
                .maxLifeTime(Duration.ofSeconds(120))              // Add this
                .evictInBackground(Duration.ofSeconds(120))
                .build();

        SslContext sslContext = createSslContext();

        HttpClient httpClient = HttpClient.create(provider)
                .secure(sslSpec -> sslSpec.sslContext(sslContext))
                .responseTimeout(Duration.ofSeconds(60))
                .doOnConnected(conn ->                            // Add this
                        conn.addHandlerLast(new ReadTimeoutHandler(60))
                                .addHandlerLast(new WriteTimeoutHandler(60))
                );

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

}
