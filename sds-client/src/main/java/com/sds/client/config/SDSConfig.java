package com.sds.client.config;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.Arrays;

/**
 * Configuration class for SDS client settings
 */
public class SDSConfig {
    
    private List<String> sdsEndpoints = Arrays.asList("http://localhost:8080");
    private String serviceType;
    private Map<String, Object> metadata = new HashMap<>();
    private int heartbeatIntervalSeconds = 10;
    private int capacityReportingIntervalSeconds = 5;
    private int connectionTimeoutMs = 5000;
    private int readTimeoutMs = 10000;
    private int maxRetries = 3;
    private int retryDelayMs = 1000;
    private boolean autoRegister = true;
    private boolean autoHeartbeat = true;
    private boolean autoCapacityReporting = true;
    
    public SDSConfig() {}
    
    public SDSConfig(String serviceType) {
        this.serviceType = serviceType;
    }
    
    // Getters and setters
    public List<String> getSdsEndpoints() { return sdsEndpoints; }
    public void setSdsEndpoints(List<String> sdsEndpoints) { this.sdsEndpoints = sdsEndpoints; }
    
    public String getServiceType() { return serviceType; }
    public void setServiceType(String serviceType) { this.serviceType = serviceType; }
    
    public Map<String, Object> getMetadata() { return metadata; }
    public void setMetadata(Map<String, Object> metadata) { this.metadata = metadata; }
    
    public int getHeartbeatIntervalSeconds() { return heartbeatIntervalSeconds; }
    public void setHeartbeatIntervalSeconds(int heartbeatIntervalSeconds) { 
        this.heartbeatIntervalSeconds = heartbeatIntervalSeconds; 
    }
    
    public int getCapacityReportingIntervalSeconds() { return capacityReportingIntervalSeconds; }
    public void setCapacityReportingIntervalSeconds(int capacityReportingIntervalSeconds) { 
        this.capacityReportingIntervalSeconds = capacityReportingIntervalSeconds; 
    }
    
    public int getConnectionTimeoutMs() { return connectionTimeoutMs; }
    public void setConnectionTimeoutMs(int connectionTimeoutMs) { this.connectionTimeoutMs = connectionTimeoutMs; }
    
    public int getReadTimeoutMs() { return readTimeoutMs; }
    public void setReadTimeoutMs(int readTimeoutMs) { this.readTimeoutMs = readTimeoutMs; }
    
    public int getMaxRetries() { return maxRetries; }
    public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
    
    public int getRetryDelayMs() { return retryDelayMs; }
    public void setRetryDelayMs(int retryDelayMs) { this.retryDelayMs = retryDelayMs; }
    
    public boolean isAutoRegister() { return autoRegister; }
    public void setAutoRegister(boolean autoRegister) { this.autoRegister = autoRegister; }
    
    public boolean isAutoHeartbeat() { return autoHeartbeat; }
    public void setAutoHeartbeat(boolean autoHeartbeat) { this.autoHeartbeat = autoHeartbeat; }
    
    public boolean isAutoCapacityReporting() { return autoCapacityReporting; }
    public void setAutoCapacityReporting(boolean autoCapacityReporting) { 
        this.autoCapacityReporting = autoCapacityReporting; 
    }
    
    // Convenience methods for metadata
    public SDSConfig withTotalSlots(int totalSlots) {
        this.metadata.put("total_slots", totalSlots);
        return this;
    }
    
    public SDSConfig withFreeSlots(int freeSlots) {
        this.metadata.put("free_slots", freeSlots);
        return this;
    }
    
    public SDSConfig withMetadata(String key, Object value) {
        this.metadata.put(key, value);
        return this;
    }
}