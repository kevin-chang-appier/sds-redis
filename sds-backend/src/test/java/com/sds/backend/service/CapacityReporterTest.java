package com.sds.backend.service;

import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.repository.NodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CapacityReporterTest {

    @Mock
    private NodeRepository nodeRepository;

    @InjectMocks
    private CapacityReporter capacityReporter;

    private Node testNode;
    private CapacityMetrics testMetrics;

    @BeforeEach
    void setUp() {
        testMetrics = new CapacityMetrics(25, 40, 0.65, 0.45);
        testNode = new Node();
        testNode.setNodeId("test-node-1");
        testNode.setServiceType("coprocessor");
        testNode.setHostname("test-host");
        testNode.setIpAddress("192.168.1.100");
        testNode.setStatus(NodeStatus.ACTIVE);
        testNode.setCapacityMetrics(testMetrics);
        testNode.setRegisteredAt(LocalDateTime.now());
    }

    @Test
    void updateCapacity_Success() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));
        when(nodeRepository.save(any(Node.class))).thenReturn(testNode);

        CapacityMetrics newMetrics = new CapacityMetrics(20, 40, 0.75, 0.55);

        // Act
        boolean result = capacityReporter.updateCapacity("test-node-1", newMetrics);

        // Assert
        assertTrue(result);
        verify(nodeRepository).findById("test-node-1");
        verify(nodeRepository).save(testNode);
        assertEquals(newMetrics, testNode.getCapacityMetrics());
    }

    @Test
    void updateCapacity_NodeNotFound() {
        // Arrange
        when(nodeRepository.findById("non-existent")).thenReturn(Optional.empty());

        CapacityMetrics newMetrics = new CapacityMetrics(20, 40, 0.75, 0.55);

        // Act
        boolean result = capacityReporter.updateCapacity("non-existent", newMetrics);

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("non-existent");
        verify(nodeRepository, never()).save(any());
    }

    @Test
    void updateCapacity_InvalidMetrics() {
        // Create invalid metrics (negative free slots)
        CapacityMetrics invalidMetrics = new CapacityMetrics();
        invalidMetrics.setTotalSlots(40);

        // Act & Assert
        assertThrows(IllegalArgumentException.class, () -> {
            invalidMetrics.setFreeSlots(-5);
        });
    }

    @Test
    void updateSlots_Success() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));
        when(nodeRepository.save(any(Node.class))).thenReturn(testNode);

        // Act
        boolean result = capacityReporter.updateSlots("test-node-1", 15);

        // Assert
        assertTrue(result);
        verify(nodeRepository).findById("test-node-1");
        verify(nodeRepository).save(testNode);
        assertEquals(15, testNode.getCapacityMetrics().getFreeSlots());
    }

    @Test
    void updateSlots_NodeNotFound() {
        // Arrange
        when(nodeRepository.findById("non-existent")).thenReturn(Optional.empty());

        // Act
        boolean result = capacityReporter.updateSlots("non-existent", 15);

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("non-existent");
        verify(nodeRepository, never()).save(any());
    }

    @Test
    void updateSlots_NodeWithoutMetrics() {
        // Arrange
        Node nodeWithoutMetrics = new Node();
        nodeWithoutMetrics.setNodeId("test-node-2");
        nodeWithoutMetrics.setCapacityMetrics(null);
        
        when(nodeRepository.findById("test-node-2")).thenReturn(Optional.of(nodeWithoutMetrics));

        // Act
        boolean result = capacityReporter.updateSlots("test-node-2", 15);

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("test-node-2");
        verify(nodeRepository, never()).save(any());
    }

    @Test
    void updateSlots_InvalidSlotCount() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));

        // Act
        boolean result = capacityReporter.updateSlots("test-node-1", 50); // Exceeds total slots

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("test-node-1");
        verify(nodeRepository, never()).save(any());
    }

    @Test
    void updateSystemMetrics_Success() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));
        when(nodeRepository.save(any(Node.class))).thenReturn(testNode);

        // Act
        boolean result = capacityReporter.updateSystemMetrics("test-node-1", 0.85, 0.70);

        // Assert
        assertTrue(result);
        verify(nodeRepository).findById("test-node-1");
        verify(nodeRepository).save(testNode);
        assertEquals(0.85, testNode.getCapacityMetrics().getCpuUsage(), 0.001);
        assertEquals(0.70, testNode.getCapacityMetrics().getMemoryUsage(), 0.001);
    }

    @Test
    void updateSystemMetrics_InvalidCpuUsage() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));

        // Act
        boolean result = capacityReporter.updateSystemMetrics("test-node-1", 1.5, 0.70); // Invalid CPU > 1.0

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("test-node-1");
        verify(nodeRepository, never()).save(any());
    }

    @Test
    void updateSystemMetrics_InvalidMemoryUsage() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));

        // Act
        boolean result = capacityReporter.updateSystemMetrics("test-node-1", 0.85, -0.1); // Invalid memory < 0

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("test-node-1");
        verify(nodeRepository, never()).save(any());
    }

    @Test
    void getCapacityMetrics_Success() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));

        // Act
        Optional<CapacityMetrics> result = capacityReporter.getCapacityMetrics("test-node-1");

        // Assert
        assertTrue(result.isPresent());
        assertEquals(testMetrics, result.get());
        verify(nodeRepository).findById("test-node-1");
    }

    @Test
    void getCapacityMetrics_NodeNotFound() {
        // Arrange
        when(nodeRepository.findById("non-existent")).thenReturn(Optional.empty());

        // Act
        Optional<CapacityMetrics> result = capacityReporter.getCapacityMetrics("non-existent");

        // Assert
        assertFalse(result.isPresent());
        verify(nodeRepository).findById("non-existent");
    }

    @Test
    void hasCapacity_SufficientCapacity() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));

        // Act
        boolean result = capacityReporter.hasCapacity("test-node-1", 20); // Less than 25 free slots

        // Assert
        assertTrue(result);
        verify(nodeRepository).findById("test-node-1");
    }

    @Test
    void hasCapacity_InsufficientCapacity() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));

        // Act
        boolean result = capacityReporter.hasCapacity("test-node-1", 30); // More than 25 free slots

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("test-node-1");
    }

    @Test
    void hasCapacity_ExactCapacity() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenReturn(Optional.of(testNode));

        // Act
        boolean result = capacityReporter.hasCapacity("test-node-1", 25); // Exactly 25 free slots

        // Assert
        assertTrue(result);
        verify(nodeRepository).findById("test-node-1");
    }

    @Test
    void hasCapacity_NodeNotFound() {
        // Arrange
        when(nodeRepository.findById("non-existent")).thenReturn(Optional.empty());

        // Act
        boolean result = capacityReporter.hasCapacity("non-existent", 10);

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("non-existent");
    }

    @Test
    void hasCapacity_NegativeRequiredSlots() {
        // Act
        boolean result = capacityReporter.hasCapacity("test-node-1", -5);

        // Assert
        assertFalse(result);
        verify(nodeRepository, never()).findById(any());
    }

    @Test
    void updateCapacity_RepositoryException() {
        // Arrange
        when(nodeRepository.findById("test-node-1")).thenThrow(new RuntimeException("Redis connection failed"));

        CapacityMetrics newMetrics = new CapacityMetrics(20, 40, 0.75, 0.55);

        // Act
        boolean result = capacityReporter.updateCapacity("test-node-1", newMetrics);

        // Assert
        assertFalse(result);
        verify(nodeRepository).findById("test-node-1");
        verify(nodeRepository, never()).save(any());
    }
}