package com.sds.backend.service;

import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.repository.NodeRepository;
import com.sds.backend.service.HeartbeatProcessor.NodeStatusStats;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class HeartbeatProcessorTest {

    @Mock
    private NodeRepository nodeRepository;

    @InjectMocks
    private HeartbeatProcessor heartbeatProcessor;

    private Node testNode;
    private CapacityMetrics testCapacityMetrics;

    @BeforeEach
    void setUp() {
        testNode = new Node("test-node-id", "test-host", "192.168.1.100", "coprocessor");
        testNode.setStatus(NodeStatus.ACTIVE);
        testNode.setLastHeartbeat(LocalDateTime.now());

        testCapacityMetrics = new CapacityMetrics();
        testCapacityMetrics.setFreeSlots(25);
        testCapacityMetrics.setTotalSlots(40);
        testCapacityMetrics.setCpuUsage(0.65);
        testCapacityMetrics.setMemoryUsage(0.45);
    }

    @Test
    void processHeartbeat_WithValidNodeId_ShouldSucceed() {
        // Given
        String nodeId = "test-node-id";
        doNothing().when(nodeRepository).updateHeartbeat(nodeId);

        // When
        boolean result = heartbeatProcessor.processHeartbeat(nodeId, null);

        // Then
        assertTrue(result);
        verify(nodeRepository).updateHeartbeat(nodeId);
        verify(nodeRepository, never()).updateCapacity(anyString(), any(CapacityMetrics.class));
    }

    @Test
    void processHeartbeat_WithCapacityMetrics_ShouldUpdateBoth() {
        // Given
        String nodeId = "test-node-id";
        doNothing().when(nodeRepository).updateHeartbeat(nodeId);
        doNothing().when(nodeRepository).updateCapacity(nodeId, testCapacityMetrics);

        // When
        boolean result = heartbeatProcessor.processHeartbeat(nodeId, testCapacityMetrics);

        // Then
        assertTrue(result);
        verify(nodeRepository).updateHeartbeat(nodeId);
        verify(nodeRepository).updateCapacity(nodeId, testCapacityMetrics);
    }

    @Test
    void processHeartbeat_WithNullNodeId_ShouldFail() {
        // When
        boolean result = heartbeatProcessor.processHeartbeat(null, testCapacityMetrics);

        // Then
        assertFalse(result);
        verify(nodeRepository, never()).updateHeartbeat(anyString());
        verify(nodeRepository, never()).updateCapacity(anyString(), any(CapacityMetrics.class));
    }

    @Test
    void processHeartbeat_WithEmptyNodeId_ShouldFail() {
        // When
        boolean result = heartbeatProcessor.processHeartbeat("", testCapacityMetrics);

        // Then
        assertFalse(result);
        verify(nodeRepository, never()).updateHeartbeat(anyString());
        verify(nodeRepository, never()).updateCapacity(anyString(), any(CapacityMetrics.class));
    }

    @Test
    void processHeartbeat_WithRepositoryException_ShouldFail() {
        // Given
        String nodeId = "test-node-id";
        doThrow(new RuntimeException("Database error")).when(nodeRepository).updateHeartbeat(nodeId);

        // When
        boolean result = heartbeatProcessor.processHeartbeat(nodeId, testCapacityMetrics);

        // Then
        assertFalse(result);
        verify(nodeRepository).updateHeartbeat(nodeId);
        verify(nodeRepository, never()).updateCapacity(anyString(), any(CapacityMetrics.class));
    }

    @Test
    void isNodeActive_WithActiveNode_ShouldReturnTrue() {
        // Given
        String nodeId = "test-node-id";
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(testNode));
        when(nodeRepository.isInMaintenanceMode(nodeId)).thenReturn(false);

        // When
        boolean result = heartbeatProcessor.isNodeActive(nodeId);

        // Then
        assertTrue(result);
        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository).isInMaintenanceMode(nodeId);
    }

    @Test
    void isNodeActive_WithInactiveNode_ShouldReturnFalse() {
        // Given
        String nodeId = "test-node-id";
        testNode.setStatus(NodeStatus.INACTIVE);
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(testNode));

        // When
        boolean result = heartbeatProcessor.isNodeActive(nodeId);

        // Then
        assertFalse(result);
        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository, never()).isInMaintenanceMode(nodeId);
    }

    @Test
    void isNodeActive_WithMaintenanceNode_ShouldReturnFalse() {
        // Given
        String nodeId = "test-node-id";
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(testNode));
        when(nodeRepository.isInMaintenanceMode(nodeId)).thenReturn(true);

        // When
        boolean result = heartbeatProcessor.isNodeActive(nodeId);

        // Then
        assertFalse(result);
        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository).isInMaintenanceMode(nodeId);
    }

    @Test
    void isNodeActive_WithNonExistentNode_ShouldReturnFalse() {
        // Given
        String nodeId = "non-existent-id";
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.empty());

        // When
        boolean result = heartbeatProcessor.isNodeActive(nodeId);

        // Then
        assertFalse(result);
        verify(nodeRepository).findById(nodeId);
        verify(nodeRepository, never()).isInMaintenanceMode(nodeId);
    }

    @Test
    void isNodeActive_WithNullNodeId_ShouldReturnFalse() {
        // When
        boolean result = heartbeatProcessor.isNodeActive(null);

        // Then
        assertFalse(result);
        verify(nodeRepository, never()).findById(anyString());
    }

    @Test
    void isNodeActive_WithRepositoryException_ShouldReturnFalse() {
        // Given
        String nodeId = "test-node-id";
        when(nodeRepository.findById(nodeId)).thenThrow(new RuntimeException("Database error"));

        // When
        boolean result = heartbeatProcessor.isNodeActive(nodeId);

        // Then
        assertFalse(result);
        verify(nodeRepository).findById(nodeId);
    }

    @Test
    void detectInactiveNodes_WithInactiveNodes_ShouldLogDetection() {
        // Given
        heartbeatProcessor.start(); // Ensure processor is running
        Node inactiveNode1 = new Node("inactive-1", "host1", "192.168.1.1", "coprocessor");
        Node inactiveNode2 = new Node("inactive-2", "host2", "192.168.1.2", "coprocessor");
        List<Node> inactiveNodes = Arrays.asList(inactiveNode1, inactiveNode2);
        
        when(nodeRepository.findInactiveNodes(30_000L)).thenReturn(inactiveNodes);

        // When
        heartbeatProcessor.detectInactiveNodes();

        // Then
        verify(nodeRepository).findInactiveNodes(30_000L);
    }

    @Test
    void detectInactiveNodes_WithNoInactiveNodes_ShouldNotLog() {
        // Given
        heartbeatProcessor.start(); // Ensure processor is running
        when(nodeRepository.findInactiveNodes(30_000L)).thenReturn(Collections.emptyList());

        // When
        heartbeatProcessor.detectInactiveNodes();

        // Then
        verify(nodeRepository).findInactiveNodes(30_000L);
    }

    @Test
    void detectInactiveNodes_WithRepositoryException_ShouldHandleGracefully() {
        // Given
        heartbeatProcessor.start(); // Ensure processor is running
        when(nodeRepository.findInactiveNodes(30_000L)).thenThrow(new RuntimeException("Database error"));

        // When & Then - Should not throw exception
        assertDoesNotThrow(() -> heartbeatProcessor.detectInactiveNodes());
        verify(nodeRepository).findInactiveNodes(30_000L);
    }

    @Test
    void cleanupInactiveNodes_WithOldInactiveNodes_ShouldCleanup() {
        // Given
        heartbeatProcessor.start(); // Ensure processor is running
        Node oldInactiveNode = new Node("old-inactive", "old-host", "192.168.1.1", "coprocessor");
        oldInactiveNode.setStatus(NodeStatus.INACTIVE);
        oldInactiveNode.setLastHeartbeat(LocalDateTime.now().minusMinutes(10)); // 10 minutes ago
        
        Node recentInactiveNode = new Node("recent-inactive", "recent-host", "192.168.1.2", "coprocessor");
        recentInactiveNode.setStatus(NodeStatus.INACTIVE);
        recentInactiveNode.setLastHeartbeat(LocalDateTime.now().minusMinutes(2)); // 2 minutes ago
        
        Node activeNode = new Node("active", "active-host", "192.168.1.3", "coprocessor");
        activeNode.setStatus(NodeStatus.ACTIVE);
        
        List<Node> allNodes = Arrays.asList(oldInactiveNode, recentInactiveNode, activeNode);
        when(nodeRepository.findAll()).thenReturn(allNodes);
        when(nodeRepository.deleteById("old-inactive")).thenReturn(true);

        // When
        heartbeatProcessor.cleanupInactiveNodes();

        // Then
        verify(nodeRepository).findAll();
        verify(nodeRepository).deleteById("old-inactive");
        verify(nodeRepository, never()).deleteById("recent-inactive");
        verify(nodeRepository, never()).deleteById("active");
    }

    @Test
    void cleanupInactiveNodes_WithNoOldInactiveNodes_ShouldNotCleanup() {
        // Given
        heartbeatProcessor.start(); // Ensure processor is running
        Node recentInactiveNode = new Node("recent-inactive", "recent-host", "192.168.1.2", "coprocessor");
        recentInactiveNode.setStatus(NodeStatus.INACTIVE);
        recentInactiveNode.setLastHeartbeat(LocalDateTime.now().minusMinutes(2)); // 2 minutes ago
        
        List<Node> allNodes = Arrays.asList(recentInactiveNode);
        when(nodeRepository.findAll()).thenReturn(allNodes);

        // When
        heartbeatProcessor.cleanupInactiveNodes();

        // Then
        verify(nodeRepository).findAll();
        verify(nodeRepository, never()).deleteById(anyString());
    }

    @Test
    void cleanupInactiveNodes_WithRepositoryException_ShouldHandleGracefully() {
        // Given
        heartbeatProcessor.start(); // Ensure processor is running
        when(nodeRepository.findAll()).thenThrow(new RuntimeException("Database error"));

        // When & Then - Should not throw exception
        assertDoesNotThrow(() -> heartbeatProcessor.cleanupInactiveNodes());
        verify(nodeRepository).findAll();
    }

    @Test
    void getHeartbeatTimeoutMillis_ShouldReturnCorrectValue() {
        // When
        long timeout = heartbeatProcessor.getHeartbeatTimeoutMillis();

        // Then
        assertEquals(30_000L, timeout);
    }

    @Test
    void getCleanupTimeoutMillis_ShouldReturnCorrectValue() {
        // When
        long timeout = heartbeatProcessor.getCleanupTimeoutMillis();

        // Then
        assertEquals(5 * 60 * 1000L, timeout);
    }

    @Test
    void isRunning_AfterStart_ShouldReturnTrue() {
        // Given
        heartbeatProcessor.start();

        // When
        boolean running = heartbeatProcessor.isRunning();

        // Then
        assertTrue(running);
    }

    @Test
    void isRunning_AfterStop_ShouldReturnFalse() {
        // Given
        heartbeatProcessor.start();
        heartbeatProcessor.stop();

        // When
        boolean running = heartbeatProcessor.isRunning();

        // Then
        assertFalse(running);
    }

    @Test
    void getNodeStatusStats_WithMixedNodes_ShouldReturnCorrectCounts() {
        // Given
        Node activeNode = new Node("active", "active-host", "192.168.1.1", "coprocessor");
        activeNode.setStatus(NodeStatus.ACTIVE);
        
        Node inactiveNode = new Node("inactive", "inactive-host", "192.168.1.2", "coprocessor");
        inactiveNode.setStatus(NodeStatus.INACTIVE);
        
        Node maintenanceNode = new Node("maintenance", "maintenance-host", "192.168.1.3", "coprocessor");
        maintenanceNode.setStatus(NodeStatus.MAINTENANCE);
        
        Node activeInMaintenanceNode = new Node("active-maintenance", "active-maintenance-host", "192.168.1.4", "coprocessor");
        activeInMaintenanceNode.setStatus(NodeStatus.ACTIVE);
        
        List<Node> allNodes = Arrays.asList(activeNode, inactiveNode, maintenanceNode, activeInMaintenanceNode);
        when(nodeRepository.findAll()).thenReturn(allNodes);
        when(nodeRepository.isInMaintenanceMode("active")).thenReturn(false);
        when(nodeRepository.isInMaintenanceMode("active-maintenance")).thenReturn(true);

        // When
        NodeStatusStats stats = heartbeatProcessor.getNodeStatusStats();

        // Then
        assertEquals(1, stats.getActiveCount());
        assertEquals(1, stats.getInactiveCount());
        assertEquals(2, stats.getMaintenanceCount()); // One MAINTENANCE + one ACTIVE in maintenance
        assertEquals(4, stats.getTotalCount());
        
        verify(nodeRepository).findAll();
        verify(nodeRepository).isInMaintenanceMode("active");
        verify(nodeRepository).isInMaintenanceMode("active-maintenance");
    }

    @Test
    void getNodeStatusStats_WithRepositoryException_ShouldReturnZeroCounts() {
        // Given
        when(nodeRepository.findAll()).thenThrow(new RuntimeException("Database error"));

        // When
        NodeStatusStats stats = heartbeatProcessor.getNodeStatusStats();

        // Then
        assertEquals(0, stats.getActiveCount());
        assertEquals(0, stats.getInactiveCount());
        assertEquals(0, stats.getMaintenanceCount());
        assertEquals(0, stats.getTotalCount());
    }

    @Test
    void nodeStatusStats_ToString_ShouldFormatCorrectly() {
        // Given
        NodeStatusStats stats = new NodeStatusStats(5, 2, 1);

        // When
        String result = stats.toString();

        // Then
        assertEquals("NodeStatusStats{active=5, inactive=2, maintenance=1, total=8}", result);
    }
}