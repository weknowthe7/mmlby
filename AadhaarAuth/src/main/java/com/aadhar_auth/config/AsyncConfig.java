package com.aadhar_auth.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;

@Configuration
@EnableAsync
@Slf4j
public class AsyncConfig {

    // tune these sensible defaults for your environment
    private static final int QUEUE_CAPACITY = 2000;
    private static final int KEEP_ALIVE_SECONDS = 60;

    @Bean(name = "taskExecutor")
    public ThreadPoolTaskExecutor taskExecutor() {
        int cores = Runtime.getRuntime().availableProcessors(); // e.g. 16

        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(Math.max(1000, cores * 8));      // e.g. 32
        executor.setMaxPoolSize(Math.max(2000, cores * 32));      // e.g. 64
        executor.setQueueCapacity(QUEUE_CAPACITY);             // pending tasks allowed
        executor.setKeepAliveSeconds(KEEP_ALIVE_SECONDS);
        executor.setThreadNamePrefix("AUA-Async-");

        // Rejection handler: log details and apply CallerRunsPolicy (backpressure)
        executor.setRejectedExecutionHandler(new RejectedExecutionHandler() {
            private final ThreadPoolExecutor.CallerRunsPolicy callerRuns = new ThreadPoolExecutor.CallerRunsPolicy();

            @Override
            public void rejectedExecution(Runnable r, ThreadPoolExecutor executor) {
                // log current pool metrics (useful for debugging/alerting)
                int poolSize = executor.getPoolSize();
                int active = executor.getActiveCount();
                int queueSize = executor.getQueue().size();
                int remaining = executor.getQueue().remainingCapacity();
                long completed = executor.getCompletedTaskCount();

                log.warn("Async queue full — applying CallerRunsPolicy. poolSize={}, active={}, queueSize={}, queueRemaining={}, completed={}. RejectedTask={}",
                        poolSize, active, queueSize, remaining, completed, r);

                // Run in caller thread to apply backpressure instead of rejecting immediately
                callerRuns.rejectedExecution(r, executor);
            }
        });

        executor.initialize();
        return executor;
    }
}
