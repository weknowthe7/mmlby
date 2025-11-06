package com.aadhar_auth.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;

public class LoggingFilter extends OncePerRequestFilter {
    private static final Logger logger = LoggerFactory.getLogger(LoggingFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();

        // Bypass actuator endpoints (especially Prometheus)
        if (uri.startsWith("/actuator") || uri.equals("/health")) {
            filterChain.doFilter(request, response);
            return;
        }

        ContentCachingRequestWrapper wrappedRequest = new ContentCachingRequestWrapper(request);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);

        long start = System.currentTimeMillis();

        filterChain.doFilter(wrappedRequest, wrappedResponse);

        long durationMs = System.currentTimeMillis() - start;
        double durationSeconds = durationMs / 1000.0;

        // Get request payload
        byte[] reqBuf = wrappedRequest.getContentAsByteArray();
        String requestPayload = (reqBuf.length > 0) ? new String(reqBuf, 0, reqBuf.length, wrappedRequest.getCharacterEncoding()) : "[empty]";

        // Get response payload
        byte[] resBuf = wrappedResponse.getContentAsByteArray();
        String responsePayload = (resBuf.length > 0) ? new String(resBuf, 0, resBuf.length, wrappedResponse.getCharacterEncoding()) : "[empty]";

        // Important: copy back response to client
        wrappedResponse.copyBodyToResponse();

        String logMessage = String.format(
                "Incoming Request info:\n➡ Method: %s\n➡ URI: %s\n➡ Client IP: %s\n➡ Request Payload: %s\nResponse info:\n➡ Status: %d\n➡ Response: %s\n➡ Processing time: %.3f seconds",
                request.getMethod(),
                request.getRequestURI(),
                request.getRemoteAddr(),
                requestPayload,
                wrappedResponse.getStatus(),
                responsePayload,
                durationSeconds
        );

        logger.info(logMessage);
    }
}
