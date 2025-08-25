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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SlotReservationServiceTest {

    @Mock
    private NodeRepository nodeRepository;

    @InjectMocks
    private SlotReservationService slotReservationService;

    private Node createTestNode(String nodeId, int totalSlots, int freeSlots) {
        Node node = new Node();
        node.setNodeId(nodeId);
        node.setHostname("test-host");
        node.setIpAddress("192.168.1.100");
        node.setServiceType("coprocessor");
        node.setStatus(NodeStatus.ACTIVE);
        node.setRegisteredAt(LocalDateTime.now());
        node.setLastHeartbeat(LocalDateTime.now());

        CapacityMetrics metrics = new CapacityMetrics();
        metrics.setTotalSlots(totalSlots);
        metrics.setFreeSlots(freeSlots);
        metrics.setCpuUsage(0.5);
        metrics.setMemoryUsage(0.6);
        metrics.setLastUpdated(LocalDateTime.now());
        node.setCapacityMetrics(metrics);

        return node;
    }

    @BeforeEach
    void setUp() {
        // Reset any state between tests
    }

    @Test
    void testReserveSlots_Success() {
        // Arrange
        String nodeId = "node-1";
        String assignmentId = "assignment-1";
        int requiredSlots = 5;
        
        Node node = createTestNode(nodeId, 20, 15);
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));
        when(nodeRepository.save(any(Node.class))).thenReturn(node);

        // Act
        boolean result = slotReservationService.reserveSlots(nodeId, requiredSlots, assignmentId);

        // Assert
        assertTrue(result);
        assertEquals(10, node.getCapacityMetrics().getFreeSlots()); // 15 - 5 = 10
        verify(nodeRepository).save(node);
    }

    @Test
    void testReserveSlots_InsufficientCapacity() {
        // Arrange
        String nodeId = "node-1";
        String assignmentId = "assignment-1";
        int requiredSlots = 20; // More than available
        
        Node node = createTestNode(nodeId, 20, 15);
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));

        // Act
        boolean result = slotReservationService.reserveSlots(nodeId, requiredSlots, assignmentId);

        // Assert
        assertFalse(result);
        assertEquals(15, node.getCapacityMetrics().getFreeSlots()); // Unchanged
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void testReserveSlots_NodeNotFound() {
        // Arrange
        String nodeId = "non-existent";
        String assignmentId = "assignment-1";
        int requiredSlots = 5;
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.empty());

        // Act
        boolean result = slotReservationService.reserveSlots(nodeId, requiredSlots, assignmentId);

        // Assert
        assertFalse(result);
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void testReserveSlots_NoCapacityMetrics() {
        // Arrange
        String nodeId = "node-1";
        String assignmentId = "assignment-1";
        int requiredSlots = 5;
        
        Node node = createTestNode(nodeId, 20, 15);
        node.setCapacityMetrics(null); // No capacity metrics
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));

        // Act
        boolean result = slotReservationService.reserveSlots(nodeId, requiredSlots, assignmentId);

        // Assert
        assertFalse(result);
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void testReleaseSlots_Success() {
        // Arrange
        String nodeId = "node-1";
        String assignmentId = "assignment-1";
        int slotsToRelease = 5;
        
        Node node = createTestNode(nodeId, 20, 10); // Currently has 10 free slots
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));
        when(nodeRepository.save(any(Node.class))).thenReturn(node);

        // Act
        boolean result = slotReservationService.releaseSlots(nodeId, slotsToRelease, assignmentId);

        // Assert
        assertTrue(result);
        assertEquals(15, node.getCapacityMetrics().getFreeSlots()); // 10 + 5 = 15
        verify(nodeRepository).save(node);
    }

    @Test
    void testReleaseSlots_ExceedsTotal() {
        // Arrange
        String nodeId = "node-1";
        String assignmentId = "assignment-1";
        int slotsToRelease = 15; // Would exceed total slots
        
        Node node = createTestNode(nodeId, 20, 10); // Currently has 10 free slots
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));
        when(nodeRepository.save(any(Node.class))).thenReturn(node);

        // Act
        boolean result = slotReservationService.releaseSlots(nodeId, slotsToRelease, assignmentId);

        // Assert
        assertTrue(result);
        assertEquals(20, node.getCapacityMetrics().getFreeSlots()); // Capped at total slots
        verify(nodeRepository).save(node);
    }

    @Test
    void testReleaseSlots_NodeNotFound() {
        // Arrange
        String nodeId = "non-existent";
        String assignmentId = "assignment-1";
        int slotsToRelease = 5;
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.empty());

        // Act
        boolean result = slotReservationService.releaseSlots(nodeId, slotsToRelease, assignmentId);

        // Assert
        assertFalse(result);
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void testHasAvailableSlots_Sufficient() {
        // Arrange
        String nodeId = "node-1";
        int requiredSlots = 10;
        
        Node node = createTestNode(nodeId, 20, 15);
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));

        // Act
        boolean result = slotReservationService.hasAvailableSlots(nodeId, requiredSlots);

        // Assert
        assertTrue(result);
    }

    @Test
    void testHasAvailableSlots_Insufficient() {
        // Arrange
        String nodeId = "node-1";
        int requiredSlots = 20;
        
        Node node = createTestNode(nodeId, 20, 15);
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));

        // Act
        boolean result = slotReservationService.hasAvailableSlots(nodeId, requiredSlots);

        // Assert
        assertFalse(result);
    }

    @Test
    void testHasAvailableSlots_NodeNotFound() {
        // Arrange
        String nodeId = "non-existent";
        int requiredSlots = 5;
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.empty());

        // Act
        boolean result = slotReservationService.hasAvailableSlots(nodeId, requiredSlots);

        // Assert
        assertFalse(result);
    }

    @Test
    void testGetCurrentFreeSlots_Success() {
        // Arrange
        String nodeId = "node-1";
        
        Node node = createTestNode(nodeId, 20, 15);
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));

        // Act
        int freeSlots = slotReservationService.getCurrentFreeSlots(nodeId);

        // Assert
        assertEquals(15, freeSlots);
    }

    @Test
    void testGetCurrentFreeSlots_NodeNotFound() {
        // Arrange
        String nodeId = "non-existent";
        
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.empty());

        // Act
        int freeSlots = slotReservationService.getCurrentFreeSlots(nodeId);

        // Assert
        assertEquals(0, freeSlots);
    }

    @Test
    void testConcurrentReservations() throws InterruptedException {
        // Arrange
        String nodeId = "node-1";
        Node node = createTestNode(nodeId, 20, 10);
        when(nodeRepository.findById(nodeId)).thenReturn(Optional.of(node));
        when(nodeRepository.save(any(Node.class))).thenReturn(node);

        // Act - Simulate concurrent reservations
        Thread thread1 = new Thread(() -> {
            slotReservationService.reserveSlots(nodeId, 5, "assignment-1");
        });
        
        Thread thread2 = new Thread(() -> {
            slotReservationService.reserveSlots(nodeId, 6, "assignment-2");
        });

        thread1.start();
        thread2.start();
        
        thread1.join();
        thread2.join();

        // Assert - Only one should succeed due to insufficient capacity
        // The exact result depends on thread scheduling, but total should not exceed capacity
        assertTrue(node.getCapacityMetrics().getFreeSlots() >= 0);
        assertTrue(node.getCapacityMetrics().getFreeSlots() <= 10);
    }
}