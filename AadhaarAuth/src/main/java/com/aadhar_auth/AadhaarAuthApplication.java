package com.aadhar_auth;

import com.aadhar_auth.filter.LoggingFilter;
import jakarta.servlet.Filter;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableAsync;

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
