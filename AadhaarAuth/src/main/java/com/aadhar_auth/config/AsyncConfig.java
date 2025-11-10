package com.aadhar_auth.config;


import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@Configuration
@Slf4j
public class AsyncConfig {
    @Bean(name = "taskExecutor")
    public Executor taskExecutor() {
        int cores = Runtime.getRuntime().availableProcessors(); // 16
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(cores * 2);         // 16
        executor.setMaxPoolSize(cores * 40);      // 48
        executor.setQueueCapacity(2000);        // still good buffer
        executor.setThreadNamePrefix("AUA-Async-");
        executor.setKeepAliveSeconds(60);
//        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setRejectedExecutionHandler((r, e) -> {
            log.error("AUA Async queue full! Rejected task: {}", r);
            throw new RejectedExecutionException("Async task queue full");
        });
        executor.initialize();
        return executor;
    }
}
