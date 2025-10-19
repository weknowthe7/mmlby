package com.aadhar_auth;
import com.aadhar_auth.filter.LoggingFilter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import jakarta.servlet.Filter;
import java.time.Duration;

@SpringBootApplication
public class AadhaarAuthApplication {
    public static void main(String[] args) {
        SpringApplication.run(AadhaarAuthApplication.class, args);
    }

    @Bean
    public RestTemplate restTemplate(){
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return new RestTemplate(factory);
    }

    @Bean
    public Filter loggingFilter() {
        return new LoggingFilter();
    }
}