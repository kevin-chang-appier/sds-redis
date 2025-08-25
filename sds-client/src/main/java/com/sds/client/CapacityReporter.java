package com.sds.client;

import com.sds.client.config.SDSConfig;
import com.sds.client.exception.SDSException;
import com.sds.client.http.SDSHttpClient;
import com.sds.client.model.ClientCapacityMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Manages automatic capacity reporting to the SDS backend with batching and retry logic
 */
public class CapacityReporter {
    private static final Logger logger = LoggerFactory.getLogger(CapacityReporter.class);
    private static final int MAX_QUEUE_SIZE = 100;
    
    private final SDSConfig config;
    private final SDSHttpClient httpClient;
    private final Supplier<String> nodeIdSupplier;
    
    private final ScheduledExecutorService scheduler;
    private final BlockingQueue<ClientCapacityMetrics> pendingUpdates;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean shutdown = new AtomicBoolean(false);
    private final AtomicReference<ClientCapacityMetrics> lastReported = new AtomicReference<>();
    
    private ScheduledFuture<?> reportingTask;
    
    public CapacityReporter(SDSConfig config, SDSHttpClient httpClient, Supplier<String> nodeIdSupplier) {
        this.config = config;
        this.httpClient = httpClient;
        this.nodeIdSupplier = nodeIdSupplier;
        this.pendingUpdates = new LinkedBlockingQueue<>(MAX_QUEUE_SIZE);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sds-capacity-reporter");
            t.setDaemon(true);
            return t;
        });
    }
    
    /**
     * Start capacity reporting
     */
    public void startReporting() {
        if (shutdown.get()) {
            logger.warn("Cannot start capacity reporting - reporter has been shutdown");
            return;
        }
        
        if (running.compareAndSet(false, true)) {
            logger.info("Starting capacity reporter with interval: {} seconds", 
                config.getCapacityReportingIntervalSeconds());
            
            reportingTask = scheduler.scheduleAtFixedRate(
                this::processCapacityUpdates,
                0, // Start immediately
                config.getCapacityReportingIntervalSeconds(),
                TimeUnit.SECONDS
            );
        } else {
            logger.warn("Capacity reporter is already running");
        }
    }
    
    /**
     * Stop capacity reporting
     */
    public void stopReporting() {
        if (running.compareAndSet(true, false)) {
            logger.info("Stopping capacity reporter");
            
            if (reportingTask != null) {
                reportingTask.cancel(false);
                reportingTask = null;
            }
            
            // Process any remaining updates
            processCapacityUpdates();
        } else {
            logger.warn("Capacity reporter is not running");
        }
    }
    
    /**
     * Shutdown the capacity reporter completely
     */
    public void shutdown() {
        shutdown.set(true);
        stopReporting();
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
     * Queue a capacity update for reporting
     */
    public void reportCapacity(ClientCapacityMetrics metrics) {
        if (metrics == null) {
            logger.warn("Ignoring null capacity metrics");
            return;
        }
        
        if (shutdown.get()) {
            logger.warn("Cannot report capacity - reporter has been shutdown");
            return;
        }
        
        // Only queue if significantly different from last reported or if queue is empty
        ClientCapacityMetrics last = lastReported.get();
        if (shouldReport(metrics, last)) {
            if (!pendingUpdates.offer(metrics)) {
                // Queue is full, remove oldest and add new
                pendingUpdates.poll();
                pendingUpdates.offer(metrics);
                logger.warn("Capacity update queue was full, dropped oldest update");
            }
            logger.debug("Queued capacity update: free={}, total={}, cpu={}, memory={}", 
                metrics.getFreeSlots(), metrics.getTotalSlots(), 
                metrics.getCpuUsage(), metrics.getMemoryUsage());
        }
    }
    
    /**
     * Force immediate capacity reporting (bypasses batching)
     */
    public void reportCapacityImmediate(ClientCapacityMetrics metrics) throws SDSException {
        if (metrics == null) {
            throw new IllegalArgumentException("Capacity metrics cannot be null");
        }
        
        String nodeId = nodeIdSupplier.get();
        if (nodeId == null) {
            throw new SDSException("Cannot report capacity - node not registered");
        }
        
        sendCapacityUpdate(nodeId, metrics);
        lastReported.set(metrics);
    }
    
    /**
     * Check if reporter is running
     */
    public boolean isRunning() {
        return running.get();
    }
    
    /**
     * Get the number of pending updates
     */
    public int getPendingUpdateCount() {
        return pendingUpdates.size();
    }
    
    /**
     * Get the last reported capacity metrics
     */
    public ClientCapacityMetrics getLastReported() {
        return lastReported.get();
    }
    
    /**
     * Process batched capacity updates
     */
    private void processCapacityUpdates() {
        String nodeId = nodeIdSupplier.get();
        if (nodeId == null) {
            logger.debug("Skipping capacity reporting - node not registered");
            return;
        }
        
        // Get the most recent update (batching - only send latest)
        ClientCapacityMetrics latestUpdate = null;
        ClientCapacityMetrics update;
        while ((update = pendingUpdates.poll()) != null) {
            latestUpdate = update;
        }
        
        if (latestUpdate != null) {
            try {
                sendCapacityUpdate(nodeId, latestUpdate);
                lastReported.set(latestUpdate);
                logger.debug("Capacity reported successfully for node: {}", nodeId);
            } catch (Exception e) {
                logger.warn("Failed to report capacity: {}", e.getMessage());
                // Re-queue the update for retry
                if (!pendingUpdates.offer(latestUpdate)) {
                    logger.warn("Failed to re-queue capacity update for retry");
                }
            }
        }
    }
    
    /**
     * Send capacity update with retry logic
     */
    private void sendCapacityUpdate(String nodeId, ClientCapacityMetrics metrics) throws SDSException {
        int maxRetries = Math.min(config.getMaxRetries(), 3); // Limit capacity retries
        long retryDelay = config.getRetryDelayMs();
        
        SDSException lastException = null;
        
        for (int attempt = 0; attempt <= maxRetries; attempt++) {
            try {
                CapacityUpdateRequest request = new CapacityUpdateRequest(metrics);
                httpClient.put("/api/v1/nodes/" + nodeId + "/capacity", request, Void.class);
                return; // Success
            } catch (SDSException e) {
                lastException = e;
                
                if (attempt < maxRetries) {
                    try {
                        Thread.sleep(retryDelay);
                        retryDelay = Math.min(retryDelay * 2, 5000); // Cap at 5 seconds
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new SDSException("Capacity reporting interrupted", ie);
                    }
                }
            }
        }
        
        throw new SDSException("Capacity reporting failed after " + (maxRetries + 1) + " attempts", lastException);
    }
    
    /**
     * Determine if capacity should be reported based on changes
     */
    private boolean shouldReport(ClientCapacityMetrics current, ClientCapacityMetrics last) {
        if (last == null) {
            return true; // Always report first time
        }
        
        // Report if slots changed
        if (current.getFreeSlots() != last.getFreeSlots() || 
            current.getTotalSlots() != last.getTotalSlots()) {
            return true;
        }
        
        // Report if CPU or memory usage changed significantly (>5%)
        if (Math.abs(current.getCpuUsage() - last.getCpuUsage()) > 0.05 ||
            Math.abs(current.getMemoryUsage() - last.getMemoryUsage()) > 0.05) {
            return true;
        }
        
        // Report if it's been too long since last report (2x reporting interval)
        LocalDateTime lastUpdate = last.getLastUpdated();
        if (lastUpdate != null) {
            long secondsSinceLastReport = java.time.Duration.between(lastUpdate, LocalDateTime.now()).getSeconds();
            if (secondsSinceLastReport > config.getCapacityReportingIntervalSeconds() * 2) {
                return true;
            }
        }
        
        return false;
    }
    
    /**
     * DTO for capacity update requests
     */
    public static class CapacityUpdateRequest {
        private int freeSlots;
        private int totalSlots;
        private double cpuUsage;
        private double memoryUsage;
        
        public CapacityUpdateRequest() {}
        
        public CapacityUpdateRequest(ClientCapacityMetrics capacity) {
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