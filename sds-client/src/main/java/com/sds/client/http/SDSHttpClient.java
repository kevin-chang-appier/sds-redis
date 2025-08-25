package com.sds.client.http;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sds.client.config.SDSConfig;
import com.sds.client.exception.SDSException;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpDelete;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * HTTP client wrapper for SDS backend communication
 */
public class SDSHttpClient {
    private static final Logger logger = LoggerFactory.getLogger(SDSHttpClient.class);
    
    private final SDSConfig config;
    private final CloseableHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private int currentEndpointIndex = 0;
    
    public SDSHttpClient(SDSConfig config) {
        this.config = config;
        this.objectMapper = new ObjectMapper();
        this.objectMapper.registerModule(new JavaTimeModule());
        
        RequestConfig requestConfig = RequestConfig.custom()
            .setConnectTimeout(config.getConnectionTimeoutMs())
            .setSocketTimeout(config.getReadTimeoutMs())
            .build();
            
        this.httpClient = HttpClients.custom()
            .setDefaultRequestConfig(requestConfig)
            .build();
    }
    
    /**
     * Perform POST request with retry logic
     */
    public <T> T post(String path, Object request, Class<T> responseType) throws SDSException {
        return executeWithRetry(() -> {
            String url = getCurrentEndpoint() + path;
            HttpPost post = new HttpPost(url);
            post.setHeader("Content-Type", "application/json");
            
            if (request != null) {
                String json = objectMapper.writeValueAsString(request);
                post.setEntity(new StringEntity(json, StandardCharsets.UTF_8));
            }
            
            HttpResponse response = httpClient.execute(post);
            return handleResponse(response, responseType);
        });
    }
    
    /**
     * Perform PUT request with retry logic
     */
    public <T> T put(String path, Object request, Class<T> responseType) throws SDSException {
        return executeWithRetry(() -> {
            String url = getCurrentEndpoint() + path;
            HttpPut put = new HttpPut(url);
            put.setHeader("Content-Type", "application/json");
            
            if (request != null) {
                String json = objectMapper.writeValueAsString(request);
                put.setEntity(new StringEntity(json, StandardCharsets.UTF_8));
            }
            
            HttpResponse response = httpClient.execute(put);
            return handleResponse(response, responseType);
        });
    }
    
    /**
     * Perform GET request with retry logic
     */
    public <T> T get(String path, Class<T> responseType) throws SDSException {
        return executeWithRetry(() -> {
            String url = getCurrentEndpoint() + path;
            HttpGet get = new HttpGet(url);
            get.setHeader("Accept", "application/json");
            
            HttpResponse response = httpClient.execute(get);
            return handleResponse(response, responseType);
        });
    }
    
    /**
     * Perform DELETE request with retry logic
     */
    public void delete(String path) throws SDSException {
        executeWithRetry(() -> {
            String url = getCurrentEndpoint() + path;
            HttpDelete delete = new HttpDelete(url);
            
            HttpResponse response = httpClient.execute(delete);
            handleResponse(response, Void.class);
            return null;
        });
    }
    
    private <T> T executeWithRetry(HttpOperation<T> operation) throws SDSException {
        List<String> endpoints = config.getSdsEndpoints();
        int maxRetries = config.getMaxRetries();
        long retryDelay = config.getRetryDelayMs();
        
        SDSException lastException = null;
        
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                return operation.execute();
            } catch (SDSException e) {
                lastException = e;
                logger.warn("HTTP request failed (attempt {}/{}): {}", 
                    attempt + 1, maxRetries + 1, e.getMessage());
            } catch (IOException e) {
                lastException = new SDSException("HTTP I/O error", e);
                logger.warn("HTTP I/O error (attempt {}/{}): {}", 
                    attempt + 1, maxRetries + 1, e.getMessage());
                
                // Try next endpoint if available
                if (endpoints.size() > 1) {
                    currentEndpointIndex = (currentEndpointIndex + 1) % endpoints.size();
                }
                
                // Wait before retry (except on last attempt)
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(retryDelay);
                        retryDelay *= 2; // Exponential backoff
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new SDSException("Request interrupted", ie);
                    }
                }
            }
        }
        
        throw new SDSException("All retry attempts failed", lastException);
    }
    
    private <T> T handleResponse(HttpResponse response, Class<T> responseType) throws SDSException {
        try {
            int statusCode = response.getStatusLine().getStatusCode();
            HttpEntity entity = response.getEntity();
            String responseBody = entity != null ? EntityUtils.toString(entity) : "";
            
            if (statusCode >= 200 && statusCode < 300) {
                if (responseType == Void.class || responseBody.isEmpty()) {
                    return null;
                }
                return objectMapper.readValue(responseBody, responseType);
            } else {
                throw new SDSException("HTTP " + statusCode + ": " + responseBody);
            }
        } catch (IOException e) {
            throw new SDSException("Failed to process HTTP response", e);
        }
    }
    
    private String getCurrentEndpoint() {
        List<String> endpoints = config.getSdsEndpoints();
        return endpoints.get(currentEndpointIndex % endpoints.size());
    }
    
    public void close() {
        try {
            httpClient.close();
        } catch (IOException e) {
            logger.warn("Error closing HTTP client", e);
        }
    }
    
    @FunctionalInterface
    private interface HttpOperation<T> {
        T execute() throws SDSException, IOException;
    }
}