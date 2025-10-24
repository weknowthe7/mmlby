package com.aadhar_auth.config;


import io.netty.channel.ChannelOption;
import io.netty.handler.timeout.ReadTimeoutHandler;
import io.netty.handler.timeout.WriteTimeoutHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
public class WebClientConfig {

    @Bean
    public WebClient webClient() {

        HttpClient httpClient = HttpClient.create()
                .responseTimeout(Duration.ofSeconds(10))                 // total response timeout
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 5000)      // connect timeout 5s
                .doOnConnected(conn -> conn
                        .addHandlerLast(new ReadTimeoutHandler(10))      // read timeout 10s
                        .addHandlerLast(new WriteTimeoutHandler(10)));   // write timeout 10s

        return WebClient.builder()
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }
}
