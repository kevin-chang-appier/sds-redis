package com.sds.backend.dto;

import java.util.Map;

/**
 * Request DTO for node registration
 */
public class RegisterNodeRequest {
    private String hostname;
    private String ipAddress;
    private String serviceType;
    private Map<String, Object> metadata;

    public RegisterNodeRequest() {}

    public RegisterNodeRequest(String hostname, String ipAddress, String serviceType, Map<String, Object> metadata) {
        this.hostname = hostname;
        this.ipAddress = ipAddress;
        this.serviceType = serviceType;
        this.metadata = metadata;
    }

    // Getters and setters
    public String getHostname() { return hostname; }
    public void setHostname(String hostname) { this.hostname = hostname; }

    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }

    public String getServiceType() { return serviceType; }
    public void setServiceType(String serviceType) { this.serviceType = serviceType; }

    public Map<String, Object> getMetadata() { return metadata; }
    public void setMetadata(Map<String, Object> metadata) { this.metadata = metadata; }
}