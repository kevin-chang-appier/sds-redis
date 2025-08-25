package com.sds.client.model;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Client-side representation of a service node
 */
public class ServiceNode {
    private String nodeId;
    private String hostname;
    private String ipAddress;
    private String serviceType;
    private Map<String, Object> metadata;
    private String status;
    private LocalDateTime lastHeartbeat;
    private LocalDateTime registeredAt;
    private ClientCapacityMetrics capacityMetrics;

    public ServiceNode() {}

    // Getters and setters
    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }

    public String getHostname() { return hostname; }
    public void setHostname(String hostname) { this.hostname = hostname; }

    public String getIpAddress() { return ipAddress; }
    public void setIpAddress(String ipAddress) { this.ipAddress = ipAddress; }

    public String getServiceType() { return serviceType; }
    public void setServiceType(String serviceType) { this.serviceType = serviceType; }

    public Map<String, Object> getMetadata() { return metadata; }
    public void setMetadata(Map<String, Object> metadata) { this.metadata = metadata; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public LocalDateTime getLastHeartbeat() { return lastHeartbeat; }
    public void setLastHeartbeat(LocalDateTime lastHeartbeat) { this.lastHeartbeat = lastHeartbeat; }

    public LocalDateTime getRegisteredAt() { return registeredAt; }
    public void setRegisteredAt(LocalDateTime registeredAt) { this.registeredAt = registeredAt; }

    public ClientCapacityMetrics getCapacityMetrics() { return capacityMetrics; }
    public void setCapacityMetrics(ClientCapacityMetrics capacityMetrics) { this.capacityMetrics = capacityMetrics; }

    // Convenience methods
    public boolean isActive() {
        return "ACTIVE".equals(status);
    }

    public boolean isInMaintenance() {
        return "MAINTENANCE".equals(status);
    }

    public Integer getTotalSlots() {
        return capacityMetrics != null ? capacityMetrics.getTotalSlots() : 
               (Integer) metadata.get("total_slots");
    }

    public Integer getFreeSlots() {
        return capacityMetrics != null ? capacityMetrics.getFreeSlots() : 
               (Integer) metadata.get("free_slots");
    }
}