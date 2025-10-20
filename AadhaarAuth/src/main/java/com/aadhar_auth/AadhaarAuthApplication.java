package com.aadhar_auth;
import com.aadhar_auth.filter.LoggingFilter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.web.client.RestTemplate;
import jakarta.servlet.Filter;

@SpringBootApplication
@EnableAsync
public class AadhaarAuthApplication {
    public static void main(String[] args) {
        SpringApplication.run(AadhaarAuthApplication.class, args);
    }

  /*  @Bean
    public RestTemplate restTemplate(){
        return new RestTemplate();
    }*/

    @Bean
    public Filter loggingFilter() {
        return new LoggingFilter();
    }
}