//package com.aadhar_auth.config;
//
//
//import io.netty.handler.timeout.ReadTimeoutHandler;
//import io.netty.handler.timeout.WriteTimeoutHandler;
//import org.springframework.context.annotation.Bean;
//import org.springframework.context.annotation.Configuration;
//
//import org.springframework.http.client.reactive.ReactorClientHttpConnector;
//import org.springframework.web.reactive.function.client.WebClient;
//import reactor.netty.http.client.HttpClient;
//import reactor.netty.resources.ConnectionProvider;
//
//import java.time.Duration;
//
//@Configuration
//public class WebClientConfig {
//
////    @Bean
////    public WebClient webClient(WebClient.Builder builder) {
////            return builder.build();
////        }
//
//    @Bean
//    public WebClient webClient() {
//        ConnectionProvider provider = ConnectionProvider.builder("aua-pool")
//                .maxConnections(2000)  // CRITICAL - increase from default 500
//                .pendingAcquireTimeout(Duration.ofSeconds(45))
//                .maxIdleTime(Duration.ofSeconds(20))
//                .maxLifeTime(Duration.ofSeconds(60))              // Add this
//                .evictInBackground(Duration.ofSeconds(120))
//                .build();
//
//        HttpClient httpClient = HttpClient.create(provider)
//                .responseTimeout(Duration.ofSeconds(30))
//                .doOnConnected(conn ->                            // Add this
//                        conn.addHandlerLast(new ReadTimeoutHandler(30))
//                                .addHandlerLast(new WriteTimeoutHandler(30))
//                );
//
//        return WebClient.builder()
//                .clientConnector(new ReactorClientHttpConnector(httpClient))
//                .build();
//    }
//
//}
