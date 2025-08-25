package com.sds.client;

import com.sds.client.config.SDSConfig;
import com.sds.client.exception.SDSException;
import com.sds.client.http.SDSHttpClient;
import com.sds.client.model.ClientCapacityMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Manages automatic heartbeat reporting to the SDS backend
 */
public class HeartbeatManager {
    private static final Logger logger = LoggerFactory.getLogger(HeartbeatManager.class);
    
    private final SDSConfig config;
    private final SDSHttpClient httpClient;
    private final Supplier<String> nodeIdSupplier;
    private final Supplier<ClientCapacityMetrics> capacitySupplier;
    
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean shutdown = new AtomicBoolean(false);
    private final AtomicInteger consecutiveFailures = new AtomicInteger(0);
    
    private ScheduledFuture<?> heartbeatTask;
    
    public HeartbeatManager(SDSConfig config, SDSHttpClient httpClient, 
                           Supplier<String> nodeIdSupplier, 
                           Supplier<ClientCapacityMetrics> capacitySupplier) {
        this.config = config;
        this.httpClient = httpClient;
        this.nodeIdSupplier = nodeIdSupplier;
        this.capacitySupplier = capacitySupplier;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sds-heartbeat");
            t.setDaemon(true);
            return t;
        });
    }
    
    /**
     * Start heartbeat reporting
     */
    public void startHeartbeat() {
        if (shutdown.get()) {
            logger.warn("Cannot start heartbeat - manager has been shutdown");
            return;
        }
        
        if (running.compareAndSet(false, true)) {
            logger.info("Starting heartbeat manager with interval: {} seconds", 
                config.getHeartbeatIntervalSeconds());
            
            heartbeatTask = scheduler.scheduleAtFixedRate(
                this::sendHeartbeat,
                0, // Start immediately
                config.getHeartbeatIntervalSeconds(),
                TimeUnit.SECONDS
            );
        } else {
            logger.warn("Heartbeat manager is already running");
        }
    }
    
    /**
     * Stop heartbeat reporting
     */
    public void stopHeartbeat() {
        if (running.compareAndSet(true, false)) {
            logger.info("Stopping heartbeat manager");
            
            if (heartbeatTask != null) {
                heartbeatTask.cancel(false);
                heartbeatTask = null;
            }
            
            consecutiveFailures.set(0);
        } else {
            logger.warn("Heartbeat manager is not running");
        }
    }
    
    /**
     * Shutdown the heartbeat manager completely
     */
    public void shutdown() {
        shutdown.set(true);
        stopHeartbeat();
        scheduler.shutdown();
        
        try {
            if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                scheduler.shutdownNow();
            }
        } catch (InterruptedException e) {
            scheduler.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
    
    /**
     * Check if heartbeat is running
     */
    public boolean isRunning() {
        return running.get();
    }
    
    /**
     * Get consecutive failure count
     */
    public int getConsecutiveFailures() {
        return consecutiveFailures.get();
    }
    
    /**
     * Send a single heartbeat with retry logic
     */
    private void sendHeartbeat() {
        String nodeId = nodeIdSupplier.get();
        if (nodeId == null) {
            logger.debug("Skipping heartbeat - node not registered");
            return;
        }
        
        ClientCapacityMetrics capacity = capacitySupplier.get();
        if (capacity == null) {
            logger.warn("Skipping heartbeat - no capacity metrics available");
            return;
        }
        
        try {
            sendHeartbeatWithRetry(nodeId, capacity);
            consecutiveFailures.set(0);
            logger.debug("Heartbeat sent successfully for node: {}", nodeId);
        } catch (Exception e) {
            int failures = consecutiveFailures.incrementAndGet();
            logger.warn("Heartbeat failed (consecutive failures: {}): {}", failures, e.getMessage());
            
            // If too many consecutive failures, consider stopping or alerting
            if (failures >= 10) {
                logger.error("Too many consecutive heartbeat failures ({}), but continuing to retry", failures);
            }
        }
    }
    
    /**
     * Send heartbeat with exponential backoff retry logic
     */
    private void sendHeartbeatWithRetry(String nodeId, ClientCapacityMetrics capacity) throws SDSException {
        int maxRetries = Math.min(config.getMaxRetries(), 3); // Limit heartbeat retries
        long retryDelay = config.getRetryDelayMs();
        
        SDSException lastException = null;
        
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                HeartbeatRequest request = new HeartbeatRequest(capacity);
                httpClient.post("/api/v1/nodes/" + nodeId + "/heartbeat", request, Void.class);
                return; // Success
            } catch (SDSException e) {
                lastException = e;
                
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(retryDelay);
                        retryDelay = Math.min(retryDelay * 2, 5000); // Cap at 5 seconds
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new SDSException("Heartbeat interrupted", ie);
                    }
                }
            }
        }
        
        throw new SDSException("Heartbeat failed after " + (maxRetries + 1) + " attempts", lastException);
    }
    
    /**
     * DTO for heartbeat requests
     */
    public static class HeartbeatRequest {
        private int freeSlots;
        private int totalSlots;
        private double cpuUsage;
        private double memoryUsage;
        
        public HeartbeatRequest() {}
        
        public HeartbeatRequest(ClientCapacityMetrics capacity) {
            this.freeSlots = capacity.getFreeSlots();
            this.totalSlots = capacity.getTotalSlots();
            this.cpuUsage = capacity.getCpuUsage();
            this.memoryUsage = capacity.getMemoryUsage();
        }
        
        // Getters and setters
        public int getFreeSlots() { return freeSlots; }
        public void setFreeSlots(int freeSlots) { this.freeSlots = freeSlots; }
        
        public int getTotalSlots() { return totalSlots; }
        public void setTotalSlots(int totalSlots) { this.totalSlots = totalSlots; }
        
        public double getCpuUsage() { return cpuUsage; }
        public void setCpuUsage(double cpuUsage) { this.cpuUsage = cpuUsage; }
        
        public double getMemoryUsage() { return memoryUsage; }
        public void setMemoryUsage(double memoryUsage) { this.memoryUsage = memoryUsage; }
    }
}