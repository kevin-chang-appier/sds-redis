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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TaskSchedulerCoordinationTest {

    @Mock
    private NodeRepository nodeRepository;

    @Mock
    private SlotReservationService slotReservationService;

    @InjectMocks
    private TaskScheduler taskScheduler;

    private Node createTestNode(String nodeId, String hostname, int totalSlots, int freeSlots) {
        Node node = new Node();
        node.setNodeId(nodeId);
        node.setHostname(hostname);
        node.setIpAddress("192.168.1.100");
        node.setServiceType("coprocessor");
        node.setStatus(NodeStatus.ACTIVE);
        node.setRegisteredAt(LocalDateTime.now());
        node.setLastHeartbeat(LocalDateTime.now());

        CapacityMetrics metrics = new CapacityMetrics();
        metrics.setTotalSlots(totalSlots);
        metrics.setFreeSlots(freeSlots);
        metrics.setCpuUsage(0.3);
        metrics.setMemoryUsage(0.4);
        metrics.setLastUpdated(LocalDateTime.now());
        node.setCapacityMetrics(metrics);

        return node;
    }

    @BeforeEach
    void setUp() {
        // Reset any state between tests
    }

    @Test
    void testAssignTask_WithAtomicReservation_Success() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(eq("node-1"), eq(5), any())).thenReturn(true);

        // Act
        TaskAssignmentResponse response = taskScheduler.assignTask(request);

        // Assert
        assertNotNull(response);
        assertEquals("task-1", response.getTaskId());
        assertEquals("node-1", response.getNodeId());
        assertEquals(5, response.getRequiredSlots());
        assertEquals(TaskAssignmentStatus.ASSIGNED, response.getStatus());
        
        verify(slotReservationService).reserveSlots(eq("node-1"), eq(5), any());
    }

    @Test
    void testAssignTask_ReservationFails() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(eq("node-1"), eq(5), any())).thenReturn(false);

        // Act & Assert
        IllegalStateException exception = assertThrows(IllegalStateException.class, 
            () -> taskScheduler.assignTask(request));
        assertEquals("Failed to reserve slots on selected node", exception.getMessage());
        
        verify(slotReservationService).reserveSlots(eq("node-1"), eq(5), any());
    }

    @Test
    void testConfirmAssignment_Success() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(any(), anyInt(), any())).thenReturn(true);
        when(slotReservationService.hasAvailableSlots(eq("node-1"), eq(0))).thenReturn(true);

        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();

        // Act
        boolean result = taskScheduler.confirmAssignment(assignmentId, "Node ready to execute");

        // Assert
        assertTrue(result);
        
        Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
        assertTrue(assignment.isPresent());
        assertEquals(TaskAssignmentStatus.CONFIRMED, assignment.get().getStatus());
        assertNotNull(assignment.get().getConfirmedAt());
    }

    @Test
    void testConfirmAssignment_NonExistentAssignment() {
        // Act
        boolean result = taskScheduler.confirmAssignment("non-existent", "message");

        // Assert
        assertFalse(result);
    }

    @Test
    void testConfirmAssignment_WrongStatus() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(any(), anyInt(), any())).thenReturn(true);

        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();
        
        // Mark as completed first
        taskScheduler.updateAssignmentStatus(assignmentId, TaskAssignmentStatus.COMPLETED, null);

        // Act
        boolean result = taskScheduler.confirmAssignment(assignmentId, "message");

        // Assert
        assertFalse(result);
    }

    @Test
    void testRollbackAssignment_Success() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(any(), anyInt(), any())).thenReturn(true);
        when(slotReservationService.releaseSlots(eq("node-1"), eq(5), any())).thenReturn(true);

        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();

        // Act
        boolean result = taskScheduler.rollbackAssignment(assignmentId, "Node became unavailable");

        // Assert
        assertTrue(result);
        
        Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
        assertTrue(assignment.isPresent());
        assertEquals(TaskAssignmentStatus.ROLLED_BACK, assignment.get().getStatus());
        assertEquals("Node became unavailable", assignment.get().getErrorMessage());
        
        verify(slotReservationService).releaseSlots(eq("node-1"), eq(5), eq(assignmentId));
    }

    @Test
    void testStartTask_Success() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(any(), anyInt(), any())).thenReturn(true);
        when(slotReservationService.hasAvailableSlots(eq("node-1"), eq(0))).thenReturn(true);

        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();
        
        // Confirm first
        taskScheduler.confirmAssignment(assignmentId, "Ready");

        // Act
        boolean result = taskScheduler.startTask(assignmentId);

        // Assert
        assertTrue(result);
        
        Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
        assertTrue(assignment.isPresent());
        assertEquals(TaskAssignmentStatus.RUNNING, assignment.get().getStatus());
    }

    @Test
    void testCompleteAssignment_Success() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(any(), anyInt(), any())).thenReturn(true);
        when(slotReservationService.hasAvailableSlots(eq("node-1"), eq(0))).thenReturn(true);
        when(slotReservationService.releaseSlots(eq("node-1"), eq(5), any())).thenReturn(true);

        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();
        
        // Confirm and start first
        taskScheduler.confirmAssignment(assignmentId, "Ready");
        taskScheduler.startTask(assignmentId);

        // Act
        boolean result = taskScheduler.completeAssignment(assignmentId);

        // Assert
        assertTrue(result);
        
        Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
        assertTrue(assignment.isPresent());
        assertEquals(TaskAssignmentStatus.COMPLETED, assignment.get().getStatus());
        assertNotNull(assignment.get().getCompletedAt());
        
        verify(slotReservationService).releaseSlots(eq("node-1"), eq(5), eq(assignmentId));
    }

    @Test
    void testFailAssignment_Success() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(any(), anyInt(), any())).thenReturn(true);
        when(slotReservationService.hasAvailableSlots(eq("node-1"), eq(0))).thenReturn(true);
        when(slotReservationService.releaseSlots(eq("node-1"), eq(5), any())).thenReturn(true);

        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();
        
        // Confirm and start first
        taskScheduler.confirmAssignment(assignmentId, "Ready");
        taskScheduler.startTask(assignmentId);

        // Act
        boolean result = taskScheduler.failAssignment(assignmentId, "Task execution failed");

        // Assert
        assertTrue(result);
        
        Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
        assertTrue(assignment.isPresent());
        assertEquals(TaskAssignmentStatus.FAILED, assignment.get().getStatus());
        assertEquals("Task execution failed", assignment.get().getErrorMessage());
        
        verify(slotReservationService).releaseSlots(eq("node-1"), eq(5), eq(assignmentId));
    }

    @Test
    void testEndToEndTaskFlow() {
        // Arrange
        TaskAssignmentRequest request = new TaskAssignmentRequest("task-1", 5, "coprocessor");
        Node node = createTestNode("node-1", "host-1", 20, 15);
        
        when(nodeRepository.findActiveByServiceType(eq("coprocessor")))
            .thenReturn(Arrays.asList(node));
        when(nodeRepository.isInMaintenanceMode(any())).thenReturn(false);
        when(slotReservationService.reserveSlots(any(), anyInt(), any())).thenReturn(true);
        when(slotReservationService.hasAvailableSlots(eq("node-1"), eq(0))).thenReturn(true);
        when(slotReservationService.releaseSlots(eq("node-1"), eq(5), any())).thenReturn(true);

        // Act - Full task lifecycle
        // 1. Assign task
        TaskAssignmentResponse response = taskScheduler.assignTask(request);
        String assignmentId = response.getAssignmentId();
        
        // 2. Confirm assignment
        boolean confirmResult = taskScheduler.confirmAssignment(assignmentId, "Node ready");
        
        // 3. Start task
        boolean startResult = taskScheduler.startTask(assignmentId);
        
        // 4. Complete task
        boolean completeResult = taskScheduler.completeAssignment(assignmentId);

        // Assert
        assertTrue(confirmResult);
        assertTrue(startResult);
        assertTrue(completeResult);
        
        Optional<TaskAssignment> finalAssignment = taskScheduler.getAssignment(assignmentId);
        assertTrue(finalAssignment.isPresent());
        assertEquals(TaskAssignmentStatus.COMPLETED, finalAssignment.get().getStatus());
        
        // Verify slot operations
        verify(slotReservationService).reserveSlots(eq("node-1"), eq(5), eq(assignmentId));
        verify(slotReservationService).releaseSlots(eq("node-1"), eq(5), eq(assignmentId));
    }
}