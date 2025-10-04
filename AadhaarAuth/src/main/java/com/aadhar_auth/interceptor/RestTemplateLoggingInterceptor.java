package com.aadhar_auth.interceptor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

public class RestTemplateLoggingInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger log = LoggerFactory.getLogger(RestTemplateLoggingInterceptor.class);

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body, ClientHttpRequestExecution execution) throws IOException {
        StringBuilder logBuilder = new StringBuilder();

        // Record start time
        long startTime = System.currentTimeMillis();

        // Build request log
        logBuilder.append("===========================Outgoing request begin================================================\n");
        logBuilder.append("URI         : ").append(request.getURI()).append("\n");
        try {
            logBuilder.append("Host Address: ").append(InetAddress.getLocalHost().getHostAddress()).append("\n");
        } catch (UnknownHostException e) {
            logBuilder.append("Host Address: unknown (").append(e.getMessage()).append(")\n");
        }
        logBuilder.append("Method      : ").append(request.getMethod()).append("\n");
        logBuilder.append("Headers     : ").append(request.getHeaders()).append("\n");
        logBuilder.append("Request body: ").append(new String(body, StandardCharsets.UTF_8)).append("\n");
        logBuilder.append("===========================Outgoing request end==================================================\n");

        // Execute the request
        ClientHttpResponse response = execution.execute(request, body);

        // Calculate time taken in seconds
        long durationMs = System.currentTimeMillis() - startTime;
        double durationSeconds = durationMs / 1000.0;

        // Build response log
        logBuilder.append("===========================Outgoing response begin===============================================\n");
        logBuilder.append("Status code    : ").append(response.getStatusCode()).append("\n");
        logBuilder.append("Status text    : ").append(response.getStatusText()).append("\n");
        logBuilder.append("Headers        : ").append(response.getHeaders()).append("\n");
        logBuilder.append("Response body  : ").append(StreamUtils.copyToString(response.getBody(), StandardCharsets.UTF_8)).append("\n");
        logBuilder.append(String.format("Processing time: %.3f seconds\n", durationSeconds));
        logBuilder.append("===========================Outgoing response end=================================================\n");

        // Log everything in a single debug call
        log.info(logBuilder.toString());

        return response;
    }
}
