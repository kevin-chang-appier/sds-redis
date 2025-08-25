package com.sds.backend.service;

import com.sds.backend.model.CapacityMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MetricCollectionServiceTest {

    @Mock
    private SystemResourceMonitor resourceMonitor;

    private MetricCollectionService metricCollectionService;

    @BeforeEach
    void setUp() {
        metricCollectionService = new MetricCollectionService(resourceMonitor);
    }

    @Test
    void collectCurrentMetrics_Success() {
        // Arrange
        when(resourceMonitor.getCpuUsage()).thenReturn(0.65);
        when(resourceMonitor.getMemoryUsage()).thenReturn(0.45);
        when(resourceMonitor.getDetailedMemoryInfo()).thenReturn(
            new SystemResourceMonitor.SystemMemoryInfo(1000, 2000, 1500, 500, 1000, 750)
        );
        when(resourceMonitor.getSystemLoadAverage()).thenReturn(1.5);
        when(resourceMonitor.getAvailableProcessors()).thenReturn(4);
        when(resourceMonitor.getUptime()).thenReturn(123456L);

        // Act
        MetricCollectionService.SystemMetrics metrics = metricCollectionService.collectCurrentMetrics();

        // Assert
        assertNotNull(metrics);
        assertEquals(0.65, metrics.getCpuUsage(), 0.001);
        assertEquals(0.45, metrics.getMemoryUsage(), 0.001);
        assertEquals(1.5, metrics.getLoadAverage(), 0.001);
        assertEquals(4, metrics.getAvailableProcessors());
        assertEquals(123456L, metrics.getUptime());
        assertTrue(metrics.getTimestamp() > 0);
        assertNotNull(metrics.getMemoryInfo());
    }

    @Test
    void collectCurrentMetrics_WithException() {
        // Arrange
        when(resourceMonitor.getCpuUsage()).thenThrow(new RuntimeException("CPU error"));

        // Act
        MetricCollectionService.SystemMetrics metrics = metricCollectionService.collectCurrentMetrics();

        // Assert
        assertNotNull(metrics);
        assertEquals(-1.0, metrics.getCpuUsage(), 0.001); // Fallback value
        assertEquals(0.0, metrics.getMemoryUsage(), 0.001); // Fallback value
    }

    @Test
    void createCapacityMetrics_Success() {
        // Arrange
        when(resourceMonitor.getCpuUsage()).thenReturn(0.65);
        when(resourceMonitor.getMemoryUsage()).thenReturn(0.45);
        when(resourceMonitor.getDetailedMemoryInfo()).thenReturn(
            new SystemResourceMonitor.SystemMemoryInfo(1000, 2000, 1500, 500, 1000, 750)
        );
        when(resourceMonitor.getSystemLoadAverage()).thenReturn(1.5);
        when(resourceMonitor.getAvailableProcessors()).thenReturn(4);
        when(resourceMonitor.getUptime()).thenReturn(123456L);

        // Act
        CapacityMetrics capacityMetrics = metricCollectionService.createCapacityMetrics(25, 40);

        // Assert
        assertNotNull(capacityMetrics);
        assertEquals(25, capacityMetrics.getFreeSlots());
        assertEquals(40, capacityMetrics.getTotalSlots());
        assertEquals(0.65, capacityMetrics.getCpuUsage(), 0.001);
        assertEquals(0.45, capacityMetrics.getMemoryUsage(), 0.001);
    }

    @Test
    void createCapacityMetrics_WithNegativeCpuUsage() {
        // Arrange
        when(resourceMonitor.getCpuUsage()).thenReturn(-1.0); // Not available
        when(resourceMonitor.getMemoryUsage()).thenReturn(0.45);
        when(resourceMonitor.getDetailedMemoryInfo()).thenReturn(
            new SystemResourceMonitor.SystemMemoryInfo(1000, 2000, 1500, 500, 1000, 750)
        );
        when(resourceMonitor.getSystemLoadAverage()).thenReturn(1.5);
        when(resourceMonitor.getAvailableProcessors()).thenReturn(4);
        when(resourceMonitor.getUptime()).thenReturn(123456L);

        // Act
        CapacityMetrics capacityMetrics = metricCollectionService.createCapacityMetrics(25, 40);

        // Assert
        assertNotNull(capacityMetrics);
        assertEquals(25, capacityMetrics.getFreeSlots());
        assertEquals(40, capacityMetrics.getTotalSlots());
        assertEquals(0.0, capacityMetrics.getCpuUsage(), 0.001); // Fallback to 0.0
        assertEquals(0.45, capacityMetrics.getMemoryUsage(), 0.001);
    }

    @Test
    void setCollectionIntervalSeconds_ValidValue() {
        // Act
        metricCollectionService.setCollectionIntervalSeconds(10);

        // Assert
        assertEquals(10, metricCollectionService.getCollectionIntervalSeconds());
    }

    @Test
    void setCollectionIntervalSeconds_InvalidValue() {
        // Arrange
        int originalInterval = metricCollectionService.getCollectionIntervalSeconds();

        // Act
        metricCollectionService.setCollectionIntervalSeconds(-5);

        // Assert - Should remain unchanged
        assertEquals(originalInterval, metricCollectionService.getCollectionIntervalSeconds());
    }

    @Test
    void systemMetrics_Constructor() {
        // Arrange
        SystemResourceMonitor.SystemMemoryInfo memoryInfo = 
            new SystemResourceMonitor.SystemMemoryInfo(1000, 2000, 1500, 500, 1000, 750);

        // Act
        MetricCollectionService.SystemMetrics metrics = new MetricCollectionService.SystemMetrics(
            0.75, 0.55, memoryInfo, 2.0, 8, 654321L, 1234567890L
        );

        // Assert
        assertEquals(0.75, metrics.getCpuUsage(), 0.001);
        assertEquals(0.55, metrics.getMemoryUsage(), 0.001);
        assertEquals(memoryInfo, metrics.getMemoryInfo());
        assertEquals(2.0, metrics.getLoadAverage(), 0.001);
        assertEquals(8, metrics.getAvailableProcessors());
        assertEquals(654321L, metrics.getUptime());
        assertEquals(1234567890L, metrics.getTimestamp());
    }

    @Test
    void systemMetrics_AvailabilityChecks() {
        // Arrange
        SystemResourceMonitor.SystemMemoryInfo memoryInfo = 
            new SystemResourceMonitor.SystemMemoryInfo(1000, 2000, 1500, 500, 1000, 750);

        // Act
        MetricCollectionService.SystemMetrics metricsAvailable = new MetricCollectionService.SystemMetrics(
            0.75, 0.55, memoryInfo, 2.0, 8, 654321L, 1234567890L
        );
        
        MetricCollectionService.SystemMetrics metricsUnavailable = new MetricCollectionService.SystemMetrics(
            -1.0, 0.55, memoryInfo, -1.0, 8, 654321L, 1234567890L
        );

        // Assert
        assertTrue(metricsAvailable.isCpuUsageAvailable());
        assertTrue(metricsAvailable.isLoadAverageAvailable());
        
        assertFalse(metricsUnavailable.isCpuUsageAvailable());
        assertFalse(metricsUnavailable.isLoadAverageAvailable());
    }

    @Test
    void isCollectionRunning_InitiallyFalse() {
        // Act & Assert
        assertFalse(metricCollectionService.isCollectionRunning());
    }

    @Test
    void collectCurrentMetrics_VerifyResourceMonitorCalls() {
        // Act
        metricCollectionService.collectCurrentMetrics();

        // Assert
        verify(resourceMonitor).getCpuUsage();
        verify(resourceMonitor).getMemoryUsage();
        verify(resourceMonitor).getDetailedMemoryInfo();
        verify(resourceMonitor).getSystemLoadAverage();
        verify(resourceMonitor).getAvailableProcessors();
        verify(resourceMonitor).getUptime();
    }
}