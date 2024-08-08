package com.aadhar_auth.config;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;

@Aspect
@Component
public class RateLimiterAspect {

    @Autowired
    private Semaphore semaphore;

    @Around("execution(* com.aadhar_auth.controller.verifyOtp(..))")
    public Object rateLimit(ProceedingJoinPoint pjp) throws Throwable {
        semaphore.acquire();
        try {
            return pjp.proceed();
        } finally {
            semaphore.release();
        }
    }
}

