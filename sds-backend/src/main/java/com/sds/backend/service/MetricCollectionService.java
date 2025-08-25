package com.sds.backend.service;

import com.sds.backend.model.CapacityMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Service for collecting system metrics at configurable intervals
 */
@Service
public class MetricCollectionService {
    private static final Logger logger = LoggerFactory.getLogger(MetricCollectionService.class);

    private final SystemResourceMonitor resourceMonitor;
    private ScheduledExecutorService executorService;
    
    @Value("${sds.metrics.collection.interval.seconds:5}")
    private int collectionIntervalSeconds;
    
    @Value("${sds.metrics.collection.enabled:true}")
    private boolean collectionEnabled;

    private Consumer<SystemMetrics> metricsConsumer;
    private volatile boolean isRunning = false;

    @Autowired
    public MetricCollectionService(SystemResourceMonitor resourceMonitor) {
        this.resourceMonitor = resourceMonitor;
    }

    @PostConstruct
    public void initialize() {
        if (collectionEnabled) {
            this.executorService = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "metric-collection-thread");
                t.setDaemon(true);
                return t;
            });
            logger.info("Metric collection service initialized with interval: {} seconds", collectionIntervalSeconds);
        } else {
            logger.info("Metric collection service disabled");
        }
    }

    @PreDestroy
    public void shutdown() {
        stopCollection();
        if (executorService != null && !executorService.isShutdown()) {
            executorService.shutdown();
            try {
                if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                    executorService.shutdownNow();
                }
            } catch (InterruptedException e) {
                executorService.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    /**
     * Starts metric collection with the configured interval
     * 
     * @param consumer Consumer to handle collected metrics
     */
    public void startCollection(Consumer<SystemMetrics> consumer) {
        if (!collectionEnabled) {
            logger.warn("Metric collection is disabled");
            return;
        }

        if (isRunning) {
            logger.warn("Metric collection is already running");
            return;
        }

        this.metricsConsumer = consumer;
        this.isRunning = true;

        executorService.scheduleAtFixedRate(
            this::collectAndReportMetrics,
            0, // Initial delay
            collectionIntervalSeconds,
            TimeUnit.SECONDS
        );

        logger.info("Started metric collection with interval: {} seconds", collectionIntervalSeconds);
    }

    /**
     * Stops metric collection
     */
    public void stopCollection() {
        if (isRunning) {
            isRunning = false;
            this.metricsConsumer = null;
            logger.info("Stopped metric collection");
        }
    }

    /**
     * Collects current system metrics synchronously
     * 
     * @return Current system metrics
     */
    public SystemMetrics collectCurrentMetrics() {
        try {
            double cpuUsage = resourceMonitor.getCpuUsage();
            double memoryUsage = resourceMonitor.getMemoryUsage();
            SystemResourceMonitor.SystemMemoryInfo memoryInfo = resourceMonitor.getDetailedMemoryInfo();
            double loadAverage = resourceMonitor.getSystemLoadAverage();
            int availableProcessors = resourceMonitor.getAvailableProcessors();
            long uptime = resourceMonitor.getUptime();

            return new SystemMetrics(
                cpuUsage,
                memoryUsage,
                memoryInfo,
                loadAverage,
                availableProcessors,
                uptime,
                System.currentTimeMillis()
            );
        } catch (Exception e) {
            logger.error("Failed to collect system metrics: {}", e.getMessage());
            return new SystemMetrics(
                -1.0, 0.0, 
                new SystemResourceMonitor.SystemMemoryInfo(0, 0, 0, 0, 0, 0),
                -1.0, 1, 0, System.currentTimeMillis()
            );
        }
    }

    /**
     * Creates CapacityMetrics from current system state with provided slot information
     * 
     * @param freeSlots Current number of free slots
     * @param totalSlots Total number of slots
     * @return CapacityMetrics object with current system metrics
     */
    public CapacityMetrics createCapacityMetrics(int freeSlots, int totalSlots) {
        SystemMetrics systemMetrics = collectCurrentMetrics();
        
        double cpuUsage = systemMetrics.getCpuUsage();
        double memoryUsage = systemMetrics.getMemoryUsage();
        
        // Use fallback values if metrics are not available
        if (cpuUsage < 0) {
            cpuUsage = 0.0;
        }
        
        return new CapacityMetrics(freeSlots, totalSlots, cpuUsage, memoryUsage);
    }

    /**
     * Checks if metric collection is currently running
     * 
     * @return true if collection is running, false otherwise
     */
    public boolean isCollectionRunning() {
        return isRunning;
    }

    /**
     * Gets the configured collection interval in seconds
     * 
     * @return Collection interval in seconds
     */
    public int getCollectionIntervalSeconds() {
        return collectionIntervalSeconds;
    }

    /**
     * Updates the collection interval (takes effect on next start)
     * 
     * @param intervalSeconds New interval in seconds
     */
    public void setCollectionIntervalSeconds(int intervalSeconds) {
        if (intervalSeconds > 0) {
            this.collectionIntervalSeconds = intervalSeconds;
            logger.info("Updated metric collection interval to: {} seconds", intervalSeconds);
        } else {
            logger.warn("Invalid collection interval: {} seconds. Must be positive.", intervalSeconds);
        }
    }

    private void collectAndReportMetrics() {
        if (!isRunning || metricsConsumer == null) {
            return;
        }

        try {
            SystemMetrics metrics = collectCurrentMetrics();
            metricsConsumer.accept(metrics);
            
            logger.debug("Collected metrics - CPU: {}, Memory: {}, Load: {}", 
                metrics.getCpuUsage(), metrics.getMemoryUsage(), metrics.getLoadAverage());
                
        } catch (Exception e) {
            logger.error("Error during metric collection: {}", e.getMessage());
        }
    }

    /**
     * Data class for system metrics
     */
    public static class SystemMetrics {
        private final double cpuUsage;
        private final double memoryUsage;
        private final SystemResourceMonitor.SystemMemoryInfo memoryInfo;
        private final double loadAverage;
        private final int availableProcessors;
        private final long uptime;
        private final long timestamp;

        public SystemMetrics(double cpuUsage, double memoryUsage, 
                           SystemResourceMonitor.SystemMemoryInfo memoryInfo,
                           double loadAverage, int availableProcessors, 
                           long uptime, long timestamp) {
            this.cpuUsage = cpuUsage;
            this.memoryUsage = memoryUsage;
            this.memoryInfo = memoryInfo;
            this.loadAverage = loadAverage;
            this.availableProcessors = availableProcessors;
            this.uptime = uptime;
            this.timestamp = timestamp;
        }

        public double getCpuUsage() { return cpuUsage; }
        public double getMemoryUsage() { return memoryUsage; }
        public SystemResourceMonitor.SystemMemoryInfo getMemoryInfo() { return memoryInfo; }
        public double getLoadAverage() { return loadAverage; }
        public int getAvailableProcessors() { return availableProcessors; }
        public long getUptime() { return uptime; }
        public long getTimestamp() { return timestamp; }

        public boolean isCpuUsageAvailable() { return cpuUsage >= 0.0; }
        public boolean isLoadAverageAvailable() { return loadAverage >= 0.0; }
    }
}