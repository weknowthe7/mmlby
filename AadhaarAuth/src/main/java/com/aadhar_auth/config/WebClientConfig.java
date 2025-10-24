package com.aadhar_auth.config;


import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClient webClient() {

        HttpClient httpClient = HttpClient.create()
                // Total response timeout (from connect to last byte)
                .responseTimeout(Duration.ofSeconds(10))

                // TCP connection timeout
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)

                // Read and Write timeout handlers
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(10))   // Read timeout = 10s
                        .addHandlerLast(new WriteTimeoutHandler(10))); // Write timeout = 10s

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_XML_VALUE)
                .build();
    }

}
