/*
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
*/
package com.aadhar_auth.interceptor;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.StreamUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Minimal modernization: single-line JSON log for request+response, uses Lombok @Slf4j.
 * Keeps behavior close to your original implementation.
 */
@Slf4j
public class RestTemplateLoggingInterceptor implements ClientHttpRequestInterceptor {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Override
    public @NotNull ClientHttpResponse intercept(HttpRequest request, byte @NotNull [] body, @NotNull ClientHttpRequestExecution execution) throws IOException {
        long startTime = System.currentTimeMillis();

        // Request details
        String uri = String.valueOf(request.getURI());
        String method = String.valueOf(request.getMethod());
        String hostAddress;
        try {
            hostAddress = InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
            hostAddress = "unknown: " + e.getMessage();
        }
        String requestBody = new String(body, StandardCharsets.UTF_8);

        // Execute and read response body into a byte[] so we can log it and still return a usable response
        ClientHttpResponse response = execution.execute(request, body);
        byte[] responseBodyBytes = StreamUtils.copyToByteArray(response.getBody());
        String responseBody = new String(responseBodyBytes, StandardCharsets.UTF_8);

        long durationMs = System.currentTimeMillis() - startTime;
        double durationSeconds = durationMs / 1000.0;

        // Build a simple map to be serialized as single-line JSON
        Map<String, Object> logMap = new HashMap<>();
        logMap.put("timestamp", Instant.now().toString());
        logMap.put("type", "OutgoingRequestResponse");
        logMap.put("uri", uri);
        logMap.put("method", method);
        logMap.put("hostAddress", hostAddress);
        logMap.put("requestHeaders", request.getHeaders());
        logMap.put("requestBody", requestBody);
        // Response fields
        try {
            response.getStatusCode();
            logMap.put("statusCode", response.getStatusCode().value());
        } catch (Exception e) {
            // in some rare cases getting status code may fail; store raw status text instead
            logMap.put("statusCode", null);
        }
        try {
            logMap.put("statusText", response.getStatusText());
        } catch (Exception e) {
            logMap.put("statusText", "unknown: " + e.getMessage());
        }
        logMap.put("responseHeaders", response.getHeaders());
        logMap.put("responseBody", responseBody);
        logMap.put("processingTimeSeconds", String.format("%.3f", durationSeconds));

        // Serialize to single-line JSON and log
        try {
            String json = MAPPER.writeValueAsString(logMap);
            log.info(json);
        } catch (Exception e) {
            // Fallback: if serialization fails, log a compact fallback string
            log.info("type=OutgoingRequestResponse uri={} method={} statusText={} processingTimeSeconds={}",
                    uri, method, logMap.get("statusText"), logMap.get("processingTimeSeconds"));
        }

        // Return a wrapper around the original response that uses the buffered body bytes
        return new BufferedClientHttpResponse(response, responseBodyBytes);
    }

    /**
         * A tiny wrapper that returns a fresh InputStream from buffered bytes so the returned response
         * can be consumed downstream after we read it for logging.
         */
        private record BufferedClientHttpResponse(ClientHttpResponse delegate,
                                                  byte[] bodyBytes) implements ClientHttpResponse {

            private BufferedClientHttpResponse(ClientHttpResponse delegate, byte[] bodyBytes) {
                this.delegate = delegate;
                this.bodyBytes = bodyBytes != null ? bodyBytes : new byte[0];
            }

            @Override
            public @NotNull HttpStatusCode getStatusCode() throws IOException {
                return delegate.getStatusCode();
            }

            /*@Override
            public int getRawStatusCode() throws IOException {
                return delegate.getStatusCode().value();
            }
    */
            @Override
            public @NotNull String getStatusText() throws IOException {
                return delegate.getStatusText();
            }

            @Override
            public void close() {
                try {
                    delegate.close();
                } catch (Exception ignored) {
                }
            }

            @Override
            public @NotNull HttpHeaders getHeaders() {
                return delegate.getHeaders();
            }

            @Override
            public @NotNull InputStream getBody() {
                return new ByteArrayInputStream(bodyBytes);
            }
        }
}
