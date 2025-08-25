package com.sds.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryMXBean;
import java.lang.management.OperatingSystemMXBean;
import java.lang.management.RuntimeMXBean;

/**
 * Service for monitoring system resource usage (CPU and memory)
 */
@Service
public class SystemResourceMonitor {
    private static final Logger logger = LoggerFactory.getLogger(SystemResourceMonitor.class);

    private final OperatingSystemMXBean osBean;
    private final MemoryMXBean memoryBean;
    private final RuntimeMXBean runtimeBean;

    // For CPU calculation
    private long lastCpuTime = 0;
    private long lastUpTime = 0;
    private int availableProcessors;

    public SystemResourceMonitor() {
        this.osBean = ManagementFactory.getOperatingSystemMXBean();
        this.memoryBean = ManagementFactory.getMemoryMXBean();
        this.runtimeBean = ManagementFactory.getRuntimeMXBean();
        this.availableProcessors = osBean.getAvailableProcessors();
        
        // Initialize CPU tracking
        initializeCpuTracking();
    }

    /**
     * Gets current CPU usage as a percentage (0.0 to 1.0)
     * 
     * @return CPU usage percentage, or -1.0 if unable to determine
     */
    public double getCpuUsage() {
        try {
            // Try to use com.sun.management.OperatingSystemMXBean if available
            if (osBean instanceof com.sun.management.OperatingSystemMXBean) {
                com.sun.management.OperatingSystemMXBean sunOsBean = 
                    (com.sun.management.OperatingSystemMXBean) osBean;
                
                double cpuUsage = sunOsBean.getProcessCpuLoad();
                
                // getProcessCpuLoad() returns -1.0 if not available
                if (cpuUsage >= 0.0) {
                    return Math.min(1.0, Math.max(0.0, cpuUsage));
                }
            }
            
            // Fallback to manual calculation using process CPU time
            return calculateCpuUsageManually();
            
        } catch (Exception e) {
            logger.warn("Failed to get CPU usage: {}", e.getMessage());
            return -1.0;
        }
    }

    /**
     * Gets current memory usage as a percentage (0.0 to 1.0)
     * 
     * @return Memory usage percentage
     */
    public double getMemoryUsage() {
        try {
            long usedMemory = memoryBean.getHeapMemoryUsage().getUsed() + 
                             memoryBean.getNonHeapMemoryUsage().getUsed();
            long maxMemory = memoryBean.getHeapMemoryUsage().getMax() + 
                            memoryBean.getNonHeapMemoryUsage().getMax();
            
            // Handle case where max memory is -1 (unlimited)
            if (maxMemory <= 0) {
                // Use committed memory as approximation
                long committedMemory = memoryBean.getHeapMemoryUsage().getCommitted() + 
                                      memoryBean.getNonHeapMemoryUsage().getCommitted();
                return committedMemory > 0 ? (double) usedMemory / committedMemory : 0.0;
            }
            
            double usage = (double) usedMemory / maxMemory;
            return Math.min(1.0, Math.max(0.0, usage));
            
        } catch (Exception e) {
            logger.warn("Failed to get memory usage: {}", e.getMessage());
            return 0.0;
        }
    }

    /**
     * Gets detailed memory information in bytes
     * 
     * @return SystemMemoryInfo object with detailed memory statistics
     */
    public SystemMemoryInfo getDetailedMemoryInfo() {
        try {
            long heapUsed = memoryBean.getHeapMemoryUsage().getUsed();
            long heapMax = memoryBean.getHeapMemoryUsage().getMax();
            long heapCommitted = memoryBean.getHeapMemoryUsage().getCommitted();
            
            long nonHeapUsed = memoryBean.getNonHeapMemoryUsage().getUsed();
            long nonHeapMax = memoryBean.getNonHeapMemoryUsage().getMax();
            long nonHeapCommitted = memoryBean.getNonHeapMemoryUsage().getCommitted();
            
            return new SystemMemoryInfo(
                heapUsed, heapMax, heapCommitted,
                nonHeapUsed, nonHeapMax, nonHeapCommitted
            );
            
        } catch (Exception e) {
            logger.warn("Failed to get detailed memory info: {}", e.getMessage());
            return new SystemMemoryInfo(0, 0, 0, 0, 0, 0);
        }
    }

    /**
     * Gets system load average (if available)
     * 
     * @return System load average, or -1.0 if not available
     */
    public double getSystemLoadAverage() {
        try {
            return osBean.getSystemLoadAverage();
        } catch (Exception e) {
            logger.warn("Failed to get system load average: {}", e.getMessage());
            return -1.0;
        }
    }

    /**
     * Gets the number of available processors
     * 
     * @return Number of available processors
     */
    public int getAvailableProcessors() {
        return availableProcessors;
    }

    /**
     * Gets JVM uptime in milliseconds
     * 
     * @return JVM uptime in milliseconds
     */
    public long getUptime() {
        return runtimeBean.getUptime();
    }

    private void initializeCpuTracking() {
        try {
            if (osBean instanceof com.sun.management.OperatingSystemMXBean) {
                com.sun.management.OperatingSystemMXBean sunOsBean = 
                    (com.sun.management.OperatingSystemMXBean) osBean;
                this.lastCpuTime = sunOsBean.getProcessCpuTime();
                this.lastUpTime = runtimeBean.getUptime();
            }
        } catch (Exception e) {
            logger.debug("Could not initialize CPU tracking: {}", e.getMessage());
        }
    }

    private double calculateCpuUsageManually() {
        try {
            if (!(osBean instanceof com.sun.management.OperatingSystemMXBean)) {
                return -1.0;
            }
            
            com.sun.management.OperatingSystemMXBean sunOsBean = 
                (com.sun.management.OperatingSystemMXBean) osBean;
            
            long currentCpuTime = sunOsBean.getProcessCpuTime();
            long currentUpTime = runtimeBean.getUptime();
            
            if (lastCpuTime == 0 || lastUpTime == 0) {
                // First call, initialize and return 0
                lastCpuTime = currentCpuTime;
                lastUpTime = currentUpTime;
                return 0.0;
            }
            
            long cpuTimeDiff = currentCpuTime - lastCpuTime;
            long upTimeDiff = (currentUpTime - lastUpTime) * 1_000_000; // Convert to nanoseconds
            
            if (upTimeDiff <= 0) {
                return 0.0;
            }
            
            double cpuUsage = (double) cpuTimeDiff / (upTimeDiff * availableProcessors);
            
            // Update for next calculation
            lastCpuTime = currentCpuTime;
            lastUpTime = currentUpTime;
            
            return Math.min(1.0, Math.max(0.0, cpuUsage));
            
        } catch (Exception e) {
            logger.warn("Failed to calculate CPU usage manually: {}", e.getMessage());
            return -1.0;
        }
    }

    /**
     * Data class for detailed memory information
     */
    public static class SystemMemoryInfo {
        private final long heapUsed;
        private final long heapMax;
        private final long heapCommitted;
        private final long nonHeapUsed;
        private final long nonHeapMax;
        private final long nonHeapCommitted;

        public SystemMemoryInfo(long heapUsed, long heapMax, long heapCommitted,
                               long nonHeapUsed, long nonHeapMax, long nonHeapCommitted) {
            this.heapUsed = heapUsed;
            this.heapMax = heapMax;
            this.heapCommitted = heapCommitted;
            this.nonHeapUsed = nonHeapUsed;
            this.nonHeapMax = nonHeapMax;
            this.nonHeapCommitted = nonHeapCommitted;
        }

        public long getHeapUsed() { return heapUsed; }
        public long getHeapMax() { return heapMax; }
        public long getHeapCommitted() { return heapCommitted; }
        public long getNonHeapUsed() { return nonHeapUsed; }
        public long getNonHeapMax() { return nonHeapMax; }
        public long getNonHeapCommitted() { return nonHeapCommitted; }
        
        public long getTotalUsed() { return heapUsed + nonHeapUsed; }
        public long getTotalMax() { return heapMax + nonHeapMax; }
        public long getTotalCommitted() { return heapCommitted + nonHeapCommitted; }
        
        public double getUsagePercentage() {
            long totalMax = getTotalMax();
            if (totalMax <= 0) {
                long totalCommitted = getTotalCommitted();
                return totalCommitted > 0 ? (double) getTotalUsed() / totalCommitted : 0.0;
            }
            return (double) getTotalUsed() / totalMax;
        }
    }
}