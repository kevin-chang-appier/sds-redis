package com.sds.backend.model;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class CapacityMetricsTest {

    @Test
    void constructor_ValidValues() {
        // Act
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Assert
        assertEquals(25, metrics.getFreeSlots());
        assertEquals(40, metrics.getTotalSlots());
        assertEquals(0.65, metrics.getCpuUsage(), 0.001);
        assertEquals(0.45, metrics.getMemoryUsage(), 0.001);
        assertNotNull(metrics.getLastUpdated());
    }

    @Test
    void constructor_InvalidNegativeFreeSlots() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            new CapacityMetrics(-5, 40, 0.65, 0.45);
        });
    }

    @Test
    void constructor_InvalidNegativeTotalSlots() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            new CapacityMetrics(25, -10, 0.65, 0.45);
        });
    }

    @Test
    void constructor_InvalidFreeSlotsExceedTotal() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            new CapacityMetrics(50, 40, 0.65, 0.45);
        });
    }

    @Test
    void constructor_InvalidCpuUsageNegative() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            new CapacityMetrics(25, 40, -0.1, 0.45);
        });
    }

    @Test
    void constructor_InvalidCpuUsageExceedsOne() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            new CapacityMetrics(25, 40, 1.5, 0.45);
        });
    }

    @Test
    void constructor_InvalidMemoryUsageNegative() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            new CapacityMetrics(25, 40, 0.65, -0.1);
        });
    }

    @Test
    void constructor_InvalidMemoryUsageExceedsOne() {
        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            new CapacityMetrics(25, 40, 0.65, 1.2);
        });
    }

    @Test
    void setFreeSlots_ValidValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);
        LocalDateTime beforeUpdate = metrics.getLastUpdated();

        // Act
        metrics.setFreeSlots(30);

        // Assert
        assertEquals(30, metrics.getFreeSlots());
        assertTrue(metrics.getLastUpdated().isAfter(beforeUpdate));
    }

    @Test
    void setFreeSlots_InvalidNegativeValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.setFreeSlots(-5);
        });
    }

    @Test
    void setFreeSlots_InvalidExceedsTotalSlots() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.setFreeSlots(50);
        });
    }

    @Test
    void setTotalSlots_ValidValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act
        metrics.setTotalSlots(60);

        // Assert
        assertEquals(60, metrics.getTotalSlots());
        assertEquals(25, metrics.getFreeSlots()); // Free slots should remain unchanged
    }

    @Test
    void setTotalSlots_InvalidNegativeValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.setTotalSlots(-10);
        });
    }

    @Test
    void setCpuUsage_ValidValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);
        LocalDateTime beforeUpdate = metrics.getLastUpdated();

        // Act
        metrics.setCpuUsage(0.85);

        // Assert
        assertEquals(0.85, metrics.getCpuUsage(), 0.001);
        assertTrue(metrics.getLastUpdated().isAfter(beforeUpdate));
    }

    @Test
    void setCpuUsage_InvalidNegativeValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.setCpuUsage(-0.1);
        });
    }

    @Test
    void setCpuUsage_InvalidExceedsOne() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.setCpuUsage(1.5);
        });
    }

    @Test
    void setMemoryUsage_ValidValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);
        LocalDateTime beforeUpdate = metrics.getLastUpdated();

        // Act
        metrics.setMemoryUsage(0.75);

        // Assert
        assertEquals(0.75, metrics.getMemoryUsage(), 0.001);
        assertTrue(metrics.getLastUpdated().isAfter(beforeUpdate));
    }

    @Test
    void setMemoryUsage_InvalidNegativeValue() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.setMemoryUsage(-0.1);
        });
    }

    @Test
    void setMemoryUsage_InvalidExceedsOne() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.setMemoryUsage(1.2);
        });
    }

    @Test
    void getUsedSlots_CalculatesCorrectly() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act
        int usedSlots = metrics.getUsedSlots();

        // Assert
        assertEquals(15, usedSlots); // 40 - 25 = 15
    }

    @Test
    void getSlotUtilization_CalculatesCorrectly() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act
        double utilization = metrics.getSlotUtilization();

        // Assert
        assertEquals(0.375, utilization, 0.001); // 15/40 = 0.375
    }

    @Test
    void getSlotUtilization_ZeroTotalSlots() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(0, 0, 0.65, 0.45);

        // Act
        double utilization = metrics.getSlotUtilization();

        // Assert
        assertEquals(0.0, utilization, 0.001);
    }

    @Test
    void validate_ValidMetrics() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertDoesNotThrow(() -> metrics.validate());
    }

    @Test
    void updateMetrics_ValidValues() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);
        LocalDateTime beforeUpdate = metrics.getLastUpdated();

        // Act
        metrics.updateMetrics(30, 50, 0.75, 0.55);

        // Assert
        assertEquals(30, metrics.getFreeSlots());
        assertEquals(50, metrics.getTotalSlots());
        assertEquals(0.75, metrics.getCpuUsage(), 0.001);
        assertEquals(0.55, metrics.getMemoryUsage(), 0.001);
        assertTrue(metrics.getLastUpdated().isAfter(beforeUpdate));
    }

    @Test
    void updateMetrics_InvalidValues() {
        // Arrange
        CapacityMetrics metrics = new CapacityMetrics(25, 40, 0.65, 0.45);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            metrics.updateMetrics(-5, 40, 0.75, 0.55); // Negative free slots
        });

        // Verify original values are unchanged
        assertEquals(25, metrics.getFreeSlots());
        assertEquals(40, metrics.getTotalSlots());
        assertEquals(0.65, metrics.getCpuUsage(), 0.001);
        assertEquals(0.45, metrics.getMemoryUsage(), 0.001);
    }

    @Test
    void boundaryValues_ZeroFreeSlots() {
        // Act & Assert
        assertDoesNotThrow(() -> {
            new CapacityMetrics(0, 40, 0.0, 0.0);
        });
    }

    @Test
    void boundaryValues_MaximumUsage() {
        // Act & Assert
        assertDoesNotThrow(() -> {
            new CapacityMetrics(0, 40, 1.0, 1.0);
        });
    }

    @Test
    void boundaryValues_EqualFreeSlotsAndTotalSlots() {
        // Act & Assert
        assertDoesNotThrow(() -> {
            new CapacityMetrics(40, 40, 0.5, 0.5);
        });
    }
}