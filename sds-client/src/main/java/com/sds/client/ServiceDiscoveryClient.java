package com.sds.client;

import com.sds.client.config.SDSConfig;
import com.sds.client.exception.RegistrationException;
import com.sds.client.exception.SDSException;
import com.sds.client.http.SDSHttpClient;
import com.sds.client.model.ClientCapacityMetrics;
import com.sds.client.model.ServiceNode;
import com.sds.client.util.NetworkUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Main client class for Service Discovery System integration
 */
public class ServiceDiscoveryClient {
    private static final Logger logger = LoggerFactory.getLogger(ServiceDiscoveryClient.class);
    
    private final SDSConfig config;
    private final SDSHttpClient httpClient;
    private final AtomicBoolean started = new AtomicBoolean(false);
    private final AtomicReference<String> nodeId = new AtomicReference<>();
    private final AtomicReference<ClientCapacityMetrics> currentCapacity = new AtomicReference<>();
    
    // Components for background services
    private HeartbeatManager heartbeatManager;
    private CapacityReporter capacityReporter;
    
    public ServiceDiscoveryClient(SDSConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("SDSConfig cannot be null");
        }
        if (config.getServiceType() == null || config.getServiceType().trim().isEmpty()) {
            throw new IllegalArgumentException("Service type must be specified in config");
        }
        
        this.config = config;
        this.httpClient = new SDSHttpClient(config);
        
        // Initialize capacity metrics from config metadata
        initializeCapacityMetrics();
        
        // Initialize heartbeat manager
        this.heartbeatManager = new HeartbeatManager(config, httpClient, nodeId::get, currentCapacity::get);
        
        // Initialize capacity reporter
        this.capacityReporter = new CapacityReporter(config, httpClient, nodeId::get);
    }
    
    /**
     * Start the SDS client - registers node and starts background services
     */
    public void start() throws SDSException {
        if (started.compareAndSet(false, true)) {
            logger.info("Starting SDS client for service type: {}", config.getServiceType());
            
            try {
                if (config.isAutoRegister()) {
                    registerNode();
                }
                
                if (config.isAutoHeartbeat()) {
                    heartbeatManager.startHeartbeat();
                }
                
                if (config.isAutoCapacityReporting()) {
                    capacityReporter.startReporting();
                }
                
                logger.info("SDS client started successfully with node ID: {}", nodeId.get());
            } catch (Exception e) {
                started.set(false);
                throw new SDSException("Failed to start SDS client", e);
            }
        } else {
            logger.warn("SDS client is already started");
        }
    }
    
    /**
     * Stop the SDS client - deregisters node and stops background services
     */
    public void stop() throws SDSException {
        if (started.compareAndSet(true, false)) {
            logger.info("Stopping SDS client");
            
            try {
                if (heartbeatManager != null) {
                    heartbeatManager.shutdown();
                }
                
                if (capacityReporter != null) {
                    capacityReporter.shutdown();
                }
                
                if (nodeId.get() != null) {
                    deregisterNode();
                }
                
                httpClient.close();
                logger.info("SDS client stopped successfully");
            } catch (Exception e) {
                throw new SDSException("Failed to stop SDS client", e);
            }
        } else {
            logger.warn("SDS client is not started");
        }
    }
    
    /**
     * Register this node with the SDS backend
     */
    public void registerNode() throws RegistrationException {
        try {
            RegisterNodeRequest request = createRegistrationRequest();
            RegisterNodeResponse response = httpClient.post("/api/v1/nodes", request, RegisterNodeResponse.class);
            
            if (response.isSuccess()) {
                nodeId.set(response.getNodeId());
                logger.info("Node registered successfully with ID: {}", response.getNodeId());
            } else {
                throw new RegistrationException("Registration failed: " + response.getMessage());
            }
        } catch (SDSException e) {
            throw new RegistrationException("Failed to register node", e);
        }
    }
    
    /**
     * Deregister this node from the SDS backend
     */
    public void deregisterNode() throws SDSException {
        String currentNodeId = nodeId.get();
        if (currentNodeId != null) {
            httpClient.delete("/api/v1/nodes/" + currentNodeId);
            nodeId.set(null);
            logger.info("Node deregistered successfully");
        }
    }
    
    /**
     * Update capacity metrics for this node
     */
    public void updateCapacity(ClientCapacityMetrics metrics) {
        if (metrics == null) {
            throw new IllegalArgumentException("Capacity metrics cannot be null");
        }
        
        currentCapacity.set(metrics);
        
        // Trigger capacity report
        if (capacityReporter != null) {
            capacityReporter.reportCapacity(metrics);
        }
        
        logger.debug("Capacity updated: free={}, total={}, cpu={}, memory={}", 
            metrics.getFreeSlots(), metrics.getTotalSlots(), 
            metrics.getCpuUsage(), metrics.getMemoryUsage());
    }
    
    /**
     * Discover nodes of a specific service type
     */
    public List<ServiceNode> discoverNodes(String serviceType) throws SDSException {
        if (serviceType == null || serviceType.trim().isEmpty()) {
            throw new IllegalArgumentException("Service type cannot be null or empty");
        }
        
        try {
            ServiceNode[] nodes = httpClient.get("/api/v1/nodes?serviceType=" + serviceType, ServiceNode[].class);
            return List.of(nodes);
        } catch (SDSException e) {
            logger.error("Failed to discover nodes for service type: {}", serviceType, e);
            throw e;
        }
    }
    
    /**
     * Get current node ID
     */
    public String getNodeId() {
        return nodeId.get();
    }
    
    /**
     * Get current capacity metrics
     */
    public ClientCapacityMetrics getCurrentCapacity() {
        return currentCapacity.get();
    }
    
    /**
     * Check if client is started
     */
    public boolean isStarted() {
        return started.get();
    }
    
    /**
     * Get configuration
     */
    public SDSConfig getConfig() {
        return config;
    }
    
    /**
     * Get heartbeat manager (for testing)
     */
    HeartbeatManager getHeartbeatManager() {
        return heartbeatManager;
    }
    
    /**
     * Get capacity reporter (for testing)
     */
    CapacityReporter getCapacityReporter() {
        return capacityReporter;
    }
    
    /**
     * Force immediate capacity reporting (bypasses batching)
     */
    public void reportCapacityImmediate() throws SDSException {
        ClientCapacityMetrics current = currentCapacity.get();
        if (current == null) {
            throw new SDSException("No capacity metrics available to report");
        }
        
        if (capacityReporter == null) {
            throw new SDSException("Capacity reporter not initialized");
        }
        
        capacityReporter.reportCapacityImmediate(current);
    }
    
    private RegisterNodeRequest createRegistrationRequest() {
        String hostname = NetworkUtils.getHostname();
        String ipAddress = NetworkUtils.getIpAddress();
        
        // Merge config metadata with current capacity
        Map<String, Object> metadata = new HashMap<>(config.getMetadata());
        ClientCapacityMetrics capacity = currentCapacity.get();
        if (capacity != null) {
            metadata.put("total_slots", capacity.getTotalSlots());
            metadata.put("free_slots", capacity.getFreeSlots());
            metadata.put("cpu_usage", capacity.getCpuUsage());
            metadata.put("memory_usage", capacity.getMemoryUsage());
        }
        
        return new RegisterNodeRequest(hostname, ipAddress, config.getServiceType(), metadata);
    }
    
    private void initializeCapacityMetrics() {
        Map<String, Object> metadata = config.getMetadata();
        
        int totalSlots = (Integer) metadata.getOrDefault("total_slots", 0);
        int freeSlots = (Integer) metadata.getOrDefault("free_slots", totalSlots);
        double cpuUsage = ((Number) metadata.getOrDefault("cpu_usage", 0.0)).doubleValue();
        double memoryUsage = ((Number) metadata.getOrDefault("memory_usage", 0.0)).doubleValue();
        
        currentCapacity.set(new ClientCapacityMetrics(freeSlots, totalSlots, cpuUsage, memoryUsage));
    }
    
    // DTOs for API communication
    public static class RegisterNodeRequest {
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
    
    public static class RegisterNodeResponse {
        private String nodeId;
        private String message;
        private boolean success;
        
        public RegisterNodeResponse() {}
        
        // Getters and setters
        public String getNodeId() { return nodeId; }
        public void setNodeId(String nodeId) { this.nodeId = nodeId; }
        
        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
        
        public boolean isSuccess() { return success; }
        public void setSuccess(boolean success) { this.success = success; }
    }
}