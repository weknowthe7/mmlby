/*
package com.aadhar_auth.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.lang.management.ManagementFactory;
import java.util.concurrent.ThreadPoolExecutor;

import com.sun.management.OperatingSystemMXBean;

@Component
@RequiredArgsConstructor
@Slf4j
@EnableScheduling
public class AsyncThreadPoolMonitor {

//    private final ThreadPoolTaskExecutor taskExecutor;

    private final AsyncConfig asyncConfig;

    // Log every 5 seconds — tune as needed
    @Scheduled(fixedRate = 2500)
    public void monitor() {
        ThreadPoolExecutor executor = asyncConfig.taskExecutor().getThreadPoolExecutor();

        int poolSize = executor.getPoolSize();
        int active = executor.getActiveCount();
        int queueSize = executor.getQueue().size();
        int remaining = executor.getQueue().remainingCapacity();
        long completed = executor.getCompletedTaskCount();

        // CPU metrics from JVM
        OperatingSystemMXBean os = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        double processCpu = os.getProcessCpuLoad() * 100;
        double systemCpu = os.getCpuLoad() * 100;

        log.info("THREAD_POOL_METRICS => PoolSize={}, Active={}, QueueSize={}, RemainingQueue={}, Completed={}, ProcessCPU={}% SystemCPU={}%",
                poolSize, active, queueSize, remaining, completed,
                String.format("%.1f", processCpu), String.format("%.1f", systemCpu));

        if (remaining <= 10) {
            log.warn("⚠ THREAD POOL NEAR CAPACITY — Only {} queue slots remaining!", remaining);
        }
    }
}
*/
