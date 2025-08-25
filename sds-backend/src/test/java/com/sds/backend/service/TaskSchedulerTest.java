package com.sds.backend.service;

import com.sds.backend.dto.TaskAssignmentRequest;
import com.sds.backend.dto.TaskAssignmentResponse;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.TaskAssignment;
import com.sds.backend.model.TaskAssignmentStatus;
import com.sds.backend.repository.NodeRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaskSchedulerTest {

    @Mock
    private NodeRepository nodeRepository;

    @InjectMocks
    private TaskScheduler taskScheduler;

    private Node createTestNode(String nodeId, String hostname, int totalSlots, int freeSlots, 
                               double cpuUsage, double memoryUsage) {
        Node node = new Node();
        node.setNodeId(nodeId);
        node.setHostname(hostname);
        node.setIpAddress("192.168.1." + nodeId.hashCode() % 255);
        node.setServiceType("coprocessor");
        node.setStatus(NodeStatus.ACTIVE);
        node.setRegisteredAt(LocalDateTime.now());
        node.setLastHeartbeat(LocalDateTime.now());

        CapacityMetrics metrics = new CapacityMetrics();
        metrics.setTotalSlots(totalSlots);
        metrics.setFreeSlots(freeSlots);
        metrics.setCpuUsage(cpuUsage);
        metrics.setMemoryUsage(memoryUsage);
        metrics.setLastUpdated(LocalDateTime.now());
        node.setCapacityMetrics(metrics);

        return node;
    }

    @BeforeEach
    void setUp() {
        // Reset any state between tests
    }

    @Test
    void testAssignTask_Success() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        
        Node node1 = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        Node node2 = createTestNode("node-2", "host-2", 30, 10, 0.6, 0.7);
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Arrays.asList(node1, node2));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);

        // Act
        TaskAssignmentResponse response = taskScheduler.assignTask(request);

        // Assert
        assertNotNull(response);
        assertEquals("task-1", response.getTaskId());
        assertEquals(5, response.getRequiredSlots());
        assertEquals(TaskAssignmentStatus.ASSIGNED, response.getStatus());
        assertNotNull(response.getAssignmentId());
        
        // Should prefer node1 due to better resource utilization
        assertEquals("node-1", response.getNodeId());
        assertEquals("host-1", response.getNodeHostname());
    }

    @Test
    void testAssignTask_PreferredNode() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        request.setPreferredNodeId("node-2");
        
        Node node1 = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        Node node2 = createTestNode("node-2", "host-2", 30, 10, 0.6, 0.7);
        
        when(nodeRepository.findById("node-2")).thenReturn(Optional.of(node2));
        when(nodeRepository.isInMaintenanceMode("node-2")).thenReturn(false);

        // Act
        TaskAssignmentResponse response = taskScheduler.assignTask(request);

        // Assert
        assertNotNull(response);
        assertEquals("node-2", response.getNodeId());
        assertEquals("host-2", response.getNodeHostname());
    }

    @Test
    void testAssignTask_InsufficientCapacity() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 25, "coprocessor");
        
        Node node1 = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        Node node2 = createTestNode("node-2", "host-2", 30, 10, 0.6, 0.7);
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Arrays.asList(node1, node2));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);

        // Act & Assert
        IllegalStateException exception = assertThrows(IllegalStateException.class, 
            () -> taskScheduler.assignTask(request));
        assertEquals("No suitable nodes available for task assignment", exception.getMessage());
    }

    @Test
    void testAssignTask_NoActiveNodes() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Collections.emptyList());

        // Act & Assert
        IllegalStateException exception = assertThrows(IllegalStateException.class, 
            () -> taskScheduler.assignTask(request));
        assertEquals("No suitable nodes available for task assignment", exception.getMessage());
    }

    @Test
    void testAssignTask_MaintenanceMode() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        
        Node node1 = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Arrays.asList(node1));
        when(nodeRepository.isInMaintenanceMode("node-1")).thenReturn(true);

        // Act & Assert
        IllegalStateException exception = assertThrows(IllegalStateException.class, 
            () -> taskScheduler.assignTask(request));
        assertEquals("No suitable nodes available for task assignment", exception.getMessage());
    }

    @Test
    void testAssignTask_NodeSelectionAlgorithm() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        
        // Node with better utilization after assignment (will be ~70%)
        Node node1 = createTestNode("node-1", "host-1", 20, 10, 0.3, 0.4);
        // Node with worse utilization after assignment (will be ~83%)
        Node node2 = createTestNode("node-2", "host-2", 30, 20, 0.2, 0.3);
        // Node with high resource usage
        Node node3 = createTestNode("node-3", "host-3", 40, 25, 0.9, 0.8);
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Arrays.asList(node1, node2, node3));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);

        // Act
        TaskAssignmentResponse response = taskScheduler.assignTask(request);

        // Assert - Should select node1 due to better overall score
        assertEquals("node-1", response.getNodeId());
    }

    @Test
    void testHasCapacity_SufficientCapacity() {
        // Arrange
        Node node = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        
        when(nodeRepository.findById("node-1")).thenReturn(Optional.of(node));
        when(nodeRepository.isInMaintenanceMode("node-1")).thenReturn(false);

        // Act
        boolean hasCapacity = taskScheduler.hasCapacity("node-1", 10);

        // Assert
        assertTrue(hasCapacity);
    }

    @Test
    void testHasCapacity_InsufficientCapacity() {
        // Arrange
        Node node = createTestNode("node-1", "host-1", 20, 5, 0.3, 0.4);
        
        when(nodeRepository.findById("node-1")).thenReturn(Optional.of(node));
        when(nodeRepository.isInMaintenanceMode("node-1")).thenReturn(false);

        // Act
        boolean hasCapacity = taskScheduler.hasCapacity("node-1", 10);

        // Assert
        assertFalse(hasCapacity);
    }

    @Test
    void testHasCapacity_NodeNotFound() {
        // Arrange
        when(nodeRepository.findById("non-existent")).thenReturn(Optional.empty());

        // Act
        boolean hasCapacity = taskScheduler.hasCapacity("non-existent", 5);

        // Assert
        assertFalse(hasCapacity);
    }

    @Test
    void testUpdateAssignmentStatus() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);

        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();

        // Act
        taskScheduler.updateAssignmentStatus(assignmentId, TaskAssignmentStatus.CONFIRMED, null);

        // Assert
        Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
        assertTrue(assignment.isPresent());
        assertEquals(TaskAssignmentStatus.CONFIRMED, assignment.get().getStatus());
        assertNotNull(assignment.get().getConfirmedAt());
    }

    @Test
    void testGetAssignmentsForNode() {
        // Arrange - Create assignments with unique task IDs
        TaskAssignmentRequest request1 = new TaskAssignmentRequest("task-node-test-1", 5, "coprocessor");
        TaskAssignmentRequest request2 = new TaskAssignmentRequest("task-node-test-2", 3, "coprocessor");
        
        Node node1 = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        Node node2 = createTestNode("node-2", "host-2", 30, 20, 0.2, 0.3);
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Arrays.asList(node1, node2));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);

        // Force assignment to node-1 by making it preferred
        request1.setPreferredNodeId("node-1");
        when(nodeRepository.findById("node-1")).thenReturn(Optional.of(node1));
        when(nodeRepository.isInMaintenanceMode("node-1")).thenReturn(false);

        taskScheduler.assignTask(request1);
        taskScheduler.assignTask(request2);

        // Act
        List<TaskAssignment> assignments = taskScheduler.getAssignmentsForNode("node-1");

        // Assert
        assertFalse(assignments.isEmpty());
        assertTrue(assignments.stream().allMatch(a -> "node-1".equals(a.getNodeId())));
        assertTrue(assignments.stream().anyMatch(a -> "task-node-test-1".equals(a.getTaskId())));
    }

    @Test
    void testGetClusterCapacity() {
        // Arrange
        Node node1 = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        Node node2 = createTestNode("node-2", "host-2", 30, 20, 0.2, 0.3);
        
        when(nodeRepository.findActiveByServiceType("coprocessor"))
            .thenReturn(Arrays.asList(node1, node2));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);

        // Act
        TaskScheduler.ClusterCapacitySummary summary = taskScheduler.getClusterCapacity("coprocessor");

        // Assert
        assertEquals(2, summary.getTotalNodes());
        assertEquals(50, summary.getTotalSlots());
        assertEquals(35, summary.getFreeSlots());
        assertEquals(15, summary.getUsedSlots());
        assertEquals(0.3, summary.getUtilization(), 0.01);
    }

    @Test
    void testGetClusterCapacity_AllServiceTypes() {
        // Arrange
        Node node1 = createTestNode("node-1", "host-1", 20, 15, 0.3, 0.4);
        Node node2 = createTestNode("node-2", "host-2", 30, 20, 0.2, 0.3);
        
        when(nodeRepository.findAll()).thenReturn(Arrays.asList(node1, node2));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);

        // Act
        TaskScheduler.ClusterCapacitySummary summary = taskScheduler.getClusterCapacity(null);

        // Assert
        assertEquals(2, summary.getTotalNodes());
        assertEquals(50, summary.getTotalSlots());
        assertEquals(35, summary.getFreeSlots());
    }
}