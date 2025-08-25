package com.sds.backend.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SystemResourceMonitorTest {

    private SystemResourceMonitor systemResourceMonitor;

    @BeforeEach
    void setUp() {
        systemResourceMonitor = new SystemResourceMonitor();
    }

    @Test
    void getCpuUsage_ReturnsValidRange() {
        // Act
        double cpuUsage = systemResourceMonitor.getCpuUsage();

        // Assert
        assertTrue(cpuUsage >= -1.0 && cpuUsage <= 1.0, 
            "CPU usage should be between -1.0 and 1.0, got: " + cpuUsage);
    }

    @Test
    void getMemoryUsage_ReturnsValidRange() {
        // Act
        double memoryUsage = systemResourceMonitor.getMemoryUsage();

        // Assert
        assertTrue(memoryUsage >= 0.0 && memoryUsage <= 1.0, 
            "Memory usage should be between 0.0 and 1.0, got: " + memoryUsage);
    }

    @Test
    void getDetailedMemoryInfo_ReturnsNonNull() {
        // Act
        SystemResourceMonitor.SystemMemoryInfo memoryInfo = systemResourceMonitor.getDetailedMemoryInfo();

        // Assert
        assertNotNull(memoryInfo);
        assertTrue(memoryInfo.getHeapUsed() >= 0);
        assertTrue(memoryInfo.getNonHeapUsed() >= 0);
        assertTrue(memoryInfo.getTotalUsed() >= 0);
    }

    @Test
    void getDetailedMemoryInfo_CalculatesCorrectTotals() {
        // Act
        SystemResourceMonitor.SystemMemoryInfo memoryInfo = systemResourceMonitor.getDetailedMemoryInfo();

        // Assert
        assertEquals(memoryInfo.getHeapUsed() + memoryInfo.getNonHeapUsed(), 
                    memoryInfo.getTotalUsed());
        assertEquals(memoryInfo.getHeapMax() + memoryInfo.getNonHeapMax(), 
                    memoryInfo.getTotalMax());
        assertEquals(memoryInfo.getHeapCommitted() + memoryInfo.getNonHeapCommitted(), 
                    memoryInfo.getTotalCommitted());
    }

    @Test
    void getDetailedMemoryInfo_UsagePercentageValidRange() {
        // Act
        SystemResourceMonitor.SystemMemoryInfo memoryInfo = systemResourceMonitor.getDetailedMemoryInfo();
        double usagePercentage = memoryInfo.getUsagePercentage();

        // Assert
        assertTrue(usagePercentage >= 0.0 && usagePercentage <= 1.0, 
            "Usage percentage should be between 0.0 and 1.0, got: " + usagePercentage);
    }

    @Test
    void getSystemLoadAverage_ReturnsValidValue() {
        // Act
        double loadAverage = systemResourceMonitor.getSystemLoadAverage();

        // Assert
        // Load average can be -1.0 if not available, or any positive value
        assertTrue(loadAverage >= -1.0, 
            "Load average should be >= -1.0, got: " + loadAverage);
    }

    @Test
    void getAvailableProcessors_ReturnsPositiveValue() {
        // Act
        int processors = systemResourceMonitor.getAvailableProcessors();

        // Assert
        assertTrue(processors > 0, 
            "Available processors should be positive, got: " + processors);
    }

    @Test
    void getUptime_ReturnsPositiveValue() {
        // Act
        long uptime = systemResourceMonitor.getUptime();

        // Assert
        assertTrue(uptime > 0, 
            "Uptime should be positive, got: " + uptime);
    }

    @Test
    void getCpuUsage_ConsistentCalls() {
        // Act - Make multiple calls
        double usage1 = systemResourceMonitor.getCpuUsage();
        
        // Wait a bit for CPU calculation
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        double usage2 = systemResourceMonitor.getCpuUsage();

        // Assert
        assertTrue(usage1 >= -1.0 && usage1 <= 1.0);
        assertTrue(usage2 >= -1.0 && usage2 <= 1.0);
    }

    @Test
    void getMemoryUsage_ConsistentCalls() {
        // Act - Make multiple calls
        double usage1 = systemResourceMonitor.getMemoryUsage();
        double usage2 = systemResourceMonitor.getMemoryUsage();

        // Assert
        assertTrue(usage1 >= 0.0 && usage1 <= 1.0);
        assertTrue(usage2 >= 0.0 && usage2 <= 1.0);
        
        // Memory usage should be relatively stable in short time
        double difference = Math.abs(usage1 - usage2);
        assertTrue(difference < 0.5, 
            "Memory usage should be relatively stable, difference: " + difference);
    }

    @Test
    void systemMemoryInfo_Constructor() {
        // Act
        SystemResourceMonitor.SystemMemoryInfo info = new SystemResourceMonitor.SystemMemoryInfo(
            1000, 2000, 1500, 500, 1000, 750
        );

        // Assert
        assertEquals(1000, info.getHeapUsed());
        assertEquals(2000, info.getHeapMax());
        assertEquals(1500, info.getHeapCommitted());
        assertEquals(500, info.getNonHeapUsed());
        assertEquals(1000, info.getNonHeapMax());
        assertEquals(750, info.getNonHeapCommitted());
        
        assertEquals(1500, info.getTotalUsed()); // 1000 + 500
        assertEquals(3000, info.getTotalMax()); // 2000 + 1000
        assertEquals(2250, info.getTotalCommitted()); // 1500 + 750
    }

    @Test
    void systemMemoryInfo_UsagePercentageWithMaxMemory() {
        // Act
        SystemResourceMonitor.SystemMemoryInfo info = new SystemResourceMonitor.SystemMemoryInfo(
            800, 1000, 900, 200, 500, 400
        );

        // Assert
        double expectedUsage = (800.0 + 200.0) / (1000.0 + 500.0); // 1000 / 1500 = 0.667
        assertEquals(expectedUsage, info.getUsagePercentage(), 0.001);
    }

    @Test
    void systemMemoryInfo_UsagePercentageWithUnlimitedMax() {
        // Act - Simulate unlimited max memory (-1)
        SystemResourceMonitor.SystemMemoryInfo info = new SystemResourceMonitor.SystemMemoryInfo(
            800, -1, 1000, 200, -1, 500
        );

        // Assert - Should use committed memory as fallback
        double expectedUsage = (800.0 + 200.0) / (1000.0 + 500.0); // 1000 / 1500 = 0.667
        assertEquals(expectedUsage, info.getUsagePercentage(), 0.001);
    }

    @Test
    void systemMemoryInfo_UsagePercentageWithZeroCommitted() {
        // Act - Edge case with zero committed memory
        SystemResourceMonitor.SystemMemoryInfo info = new SystemResourceMonitor.SystemMemoryInfo(
            0, -1, 0, 0, -1, 0
        );

        // Assert - Should return 0.0 when no memory info available
        assertEquals(0.0, info.getUsagePercentage(), 0.001);
    }

    @Test
    void multipleInstances_IndependentOperation() {
        // Act
        SystemResourceMonitor monitor1 = new SystemResourceMonitor();
        SystemResourceMonitor monitor2 = new SystemResourceMonitor();

        double cpu1 = monitor1.getCpuUsage();
        double cpu2 = monitor2.getCpuUsage();
        double memory1 = monitor1.getMemoryUsage();
        double memory2 = monitor2.getMemoryUsage();

        // Assert - Both monitors should work independently
        assertTrue(cpu1 >= -1.0 && cpu1 <= 1.0);
        assertTrue(cpu2 >= -1.0 && cpu2 <= 1.0);
        assertTrue(memory1 >= 0.0 && memory1 <= 1.0);
        assertTrue(memory2 >= 0.0 && memory2 <= 1.0);
    }
}