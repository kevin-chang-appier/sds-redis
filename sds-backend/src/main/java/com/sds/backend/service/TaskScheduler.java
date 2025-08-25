package com.sds.backend.service;

import com.sds.backend.dto.TaskAssignmentRequest;
import com.sds.backend.dto.TaskAssignmentResponse;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.TaskAssignment;
import com.sds.backend.model.TaskAssignmentStatus;
import com.sds.backend.repository.NodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Service for scheduling and assigning tasks to coprocessor nodes
 */
@Service("sdsTaskScheduler")
public class TaskScheduler {
    private static final Logger logger = LoggerFactory.getLogger(TaskScheduler.class);

    @Autowired
    private NodeRepository nodeRepository;

    @Autowired
    private SlotReservationService slotReservationService;

    // In-memory storage for task assignments (in production, this would be Redis)
    private final Map<String, TaskAssignment> taskAssignments = new ConcurrentHashMap<>();

    /**
     * Assign a task to the best available coprocessor node
     */
    public TaskAssignmentResponse assignTask(TaskAssignmentRequest request) {
        // Basic validation
        if (request.getTaskId() == null || request.getTaskId().trim().isEmpty()) {
            throw new IllegalArgumentException("Task ID is required");
        }
        if (request.getRequiredSlots() == null || request.getRequiredSlots() < 1) {
            throw new IllegalArgumentException("Required slots must be at least 1");
        }
        if (request.getServiceType() == null || request.getServiceType().trim().isEmpty()) {
            throw new IllegalArgumentException("Service type is required");
        }

        logger.info("Attempting to assign task {} requiring {} slots for service type {}", 
                   request.getTaskId(), request.getRequiredSlots(), request.getServiceType());

        // Find suitable nodes
        List<Node> candidateNodes = findSuitableNodes(request);
        
        if (candidateNodes.isEmpty()) {
            throw new IllegalStateException("No suitable nodes available for task assignment");
        }

        // Select the best node using scheduling algorithm
        Node selectedNode = selectBestNode(candidateNodes, request);
        
        // Create task assignment
        String assignmentId = UUID.randomUUID().toString();
        TaskAssignment assignment = new TaskAssignment(
            assignmentId, 
            request.getTaskId(), 
            selectedNode.getNodeId(), 
            request.getRequiredSlots()
        );

        // Atomically reserve slots on the selected node
        boolean reservationSuccess = slotReservationService.reserveSlots(
            selectedNode.getNodeId(), 
            request.getRequiredSlots(), 
            assignmentId
        );

        if (!reservationSuccess) {
            logger.warn("Failed to reserve slots on node {} for task {}", 
                       selectedNode.getNodeId(), request.getTaskId());
            throw new IllegalStateException("Failed to reserve slots on selected node");
        }

        // Store assignment only after successful reservation
        taskAssignments.put(assignmentId, assignment);
        
        logger.info("Task {} assigned to node {} ({}) with {} slots reserved", 
                   request.getTaskId(), selectedNode.getNodeId(), selectedNode.getHostname(), 
                   request.getRequiredSlots());

        return new TaskAssignmentResponse(assignment, selectedNode.getHostname(), selectedNode.getIpAddress());
    }

    /**
     * Find nodes suitable for the task based on capacity and availability
     */
    private List<Node> findSuitableNodes(TaskAssignmentRequest request) {
        List<Node> allNodes;
        
        // If preferred node is specified, check it first
        if (request.getPreferredNodeId() != null && !request.getPreferredNodeId().trim().isEmpty()) {
            Optional<Node> preferredNode = nodeRepository.findById(request.getPreferredNodeId());
            if (preferredNode.isPresent() && isNodeSuitable(preferredNode.get(), request)) {
                return Collections.singletonList(preferredNode.get());
            }
        }

        // Get all active nodes of the specified service type
        allNodes = nodeRepository.findActiveByServiceType(request.getServiceType());

        return allNodes.stream()
            .filter(node -> isNodeSuitable(node, request))
            .collect(Collectors.toList());
    }

    /**
     * Check if a node is suitable for the task
     */
    private boolean isNodeSuitable(Node node, TaskAssignmentRequest request) {
        // Check if node is active
        if (!NodeStatus.ACTIVE.equals(node.getStatus())) {
            return false;
        }

        // Check if node is in maintenance mode
        if (nodeRepository.isInMaintenanceMode(node.getNodeId())) {
            return false;
        }

        // Check if node has sufficient capacity
        if (node.getCapacityMetrics() == null) {
            return false;
        }

        int availableSlots = node.getCapacityMetrics().getFreeSlots();
        return availableSlots >= request.getRequiredSlots();
    }

    /**
     * Select the best node from candidates using scheduling algorithm
     * Currently implements a simple "best fit" algorithm that prefers nodes with:
     * 1. Sufficient capacity but not excessive over-capacity
     * 2. Lower utilization (more available slots)
     * 3. Better performance metrics (lower CPU/memory usage)
     */
    private Node selectBestNode(List<Node> candidates, TaskAssignmentRequest request) {
        return candidates.stream()
            .min(Comparator.comparing(node -> calculateNodeScore(node, request.getRequiredSlots())))
            .orElseThrow(() -> new IllegalStateException("No suitable node found"));
    }

    /**
     * Calculate a score for node selection (lower is better)
     */
    private double calculateNodeScore(Node node, int requiredSlots) {
        if (node.getCapacityMetrics() == null) {
            return Double.MAX_VALUE;
        }

        int freeSlots = node.getCapacityMetrics().getFreeSlots();
        int totalSlots = node.getCapacityMetrics().getTotalSlots();
        double cpuUsage = node.getCapacityMetrics().getCpuUsage();
        double memoryUsage = node.getCapacityMetrics().getMemoryUsage();

        // Insufficient capacity gets maximum score
        if (freeSlots < requiredSlots) {
            return Double.MAX_VALUE;
        }

        // Calculate utilization after task assignment
        double futureUtilization = (double)(totalSlots - freeSlots + requiredSlots) / totalSlots;
        
        // Prefer nodes that will have moderate utilization (not too empty, not too full)
        double utilizationScore = Math.abs(futureUtilization - 0.7); // Target 70% utilization
        
        // Factor in current resource usage
        double resourceScore = (cpuUsage + memoryUsage) / 2.0;
        
        // Combine scores (weighted)
        return utilizationScore * 0.6 + resourceScore * 0.4;
    }

    /**
     * Get all task assignments
     */
    public List<TaskAssignment> getAllAssignments() {
        return new ArrayList<>(taskAssignments.values());
    }

    /**
     * Get task assignment by ID
     */
    public Optional<TaskAssignment> getAssignment(String assignmentId) {
        return Optional.ofNullable(taskAssignments.get(assignmentId));
    }

    /**
     * Get assignments for a specific node
     */
    public List<TaskAssignment> getAssignmentsForNode(String nodeId) {
        return taskAssignments.values().stream()
            .filter(assignment -> nodeId.equals(assignment.getNodeId()))
            .collect(Collectors.toList());
    }

    /**
     * Get assignments for a specific task
     */
    public List<TaskAssignment> getAssignmentsForTask(String taskId) {
        return taskAssignments.values().stream()
            .filter(assignment -> taskId.equals(assignment.getTaskId()))
            .collect(Collectors.toList());
    }

    /**
     * Update assignment status
     */
    public void updateAssignmentStatus(String assignmentId, TaskAssignmentStatus status, String message) {
        TaskAssignment assignment = taskAssignments.get(assignmentId);
        if (assignment != null) {
            assignment.setStatus(status);
            if (message != null) {
                assignment.setErrorMessage(message);
            }
            
            switch (status) {
                case CONFIRMED:
                    assignment.markConfirmed();
                    break;
                case COMPLETED:
                    assignment.markCompleted();
                    break;
                case FAILED:
                    assignment.markFailed(message);
                    break;
                case ROLLED_BACK:
                    assignment.markRolledBack(message);
                    break;
            }
            
            logger.info("Assignment {} status updated to {}", assignmentId, status);
        }
    }

    /**
     * Confirm task assignment - node acknowledges it can execute the task
     */
    public boolean confirmAssignment(String assignmentId, String nodeConfirmationMessage) {
        TaskAssignment assignment = taskAssignments.get(assignmentId);
        if (assignment == null) {
            logger.warn("Cannot confirm non-existent assignment: {}", assignmentId);
            return false;
        }

        if (assignment.getStatus() != TaskAssignmentStatus.ASSIGNED) {
            logger.warn("Cannot confirm assignment {} in status {}", assignmentId, assignment.getStatus());
            return false;
        }

        // Verify node still has the reserved slots
        if (!slotReservationService.hasAvailableSlots(assignment.getNodeId(), 0)) {
            logger.warn("Node {} no longer available for assignment {}", 
                       assignment.getNodeId(), assignmentId);
            return false;
        }

        assignment.markConfirmed();
        assignment.setErrorMessage(nodeConfirmationMessage);
        
        logger.info("Assignment {} confirmed by node {}", assignmentId, assignment.getNodeId());
        return true;
    }

    /**
     * Rollback task assignment - release reserved slots and mark as rolled back
     */
    public boolean rollbackAssignment(String assignmentId, String reason) {
        TaskAssignment assignment = taskAssignments.get(assignmentId);
        if (assignment == null) {
            logger.warn("Cannot rollback non-existent assignment: {}", assignmentId);
            return false;
        }

        // Only rollback assignments that haven't completed
        if (assignment.getStatus() == TaskAssignmentStatus.COMPLETED) {
            logger.warn("Cannot rollback completed assignment: {}", assignmentId);
            return false;
        }

        // Release the reserved slots
        boolean releaseSuccess = slotReservationService.releaseSlots(
            assignment.getNodeId(), 
            assignment.getRequiredSlots(), 
            assignmentId
        );

        if (!releaseSuccess) {
            logger.error("Failed to release slots during rollback for assignment {}", assignmentId);
            // Continue with rollback even if slot release fails
        }

        assignment.markRolledBack(reason);
        
        logger.info("Assignment {} rolled back: {}", assignmentId, reason);
        return true;
    }

    /**
     * Mark task as started - transition from CONFIRMED to RUNNING
     */
    public boolean startTask(String assignmentId) {
        TaskAssignment assignment = taskAssignments.get(assignmentId);
        if (assignment == null) {
            logger.warn("Cannot start non-existent assignment: {}", assignmentId);
            return false;
        }

        if (assignment.getStatus() != TaskAssignmentStatus.CONFIRMED) {
            logger.warn("Cannot start assignment {} in status {}", assignmentId, assignment.getStatus());
            return false;
        }

        assignment.setStatus(TaskAssignmentStatus.RUNNING);
        
        logger.info("Task {} started on node {}", assignment.getTaskId(), assignment.getNodeId());
        return true;
    }

    /**
     * Complete task assignment - release slots and mark as completed
     */
    public boolean completeAssignment(String assignmentId) {
        TaskAssignment assignment = taskAssignments.get(assignmentId);
        if (assignment == null) {
            logger.warn("Cannot complete non-existent assignment: {}", assignmentId);
            return false;
        }

        if (assignment.getStatus() != TaskAssignmentStatus.RUNNING) {
            logger.warn("Cannot complete assignment {} in status {}", assignmentId, assignment.getStatus());
            return false;
        }

        // Release the slots back to the node
        boolean releaseSuccess = slotReservationService.releaseSlots(
            assignment.getNodeId(), 
            assignment.getRequiredSlots(), 
            assignmentId
        );

        if (!releaseSuccess) {
            logger.error("Failed to release slots after task completion for assignment {}", assignmentId);
            // Continue with completion even if slot release fails
        }

        assignment.markCompleted();
        
        logger.info("Assignment {} completed on node {}", assignmentId, assignment.getNodeId());
        return true;
    }

    /**
     * Fail task assignment - release slots and mark as failed
     */
    public boolean failAssignment(String assignmentId, String errorMessage) {
        TaskAssignment assignment = taskAssignments.get(assignmentId);
        if (assignment == null) {
            logger.warn("Cannot fail non-existent assignment: {}", assignmentId);
            return false;
        }

        // Can fail assignments in any status except COMPLETED
        if (assignment.getStatus() == TaskAssignmentStatus.COMPLETED) {
            logger.warn("Cannot fail completed assignment: {}", assignmentId);
            return false;
        }

        // Release the slots back to the node
        boolean releaseSuccess = slotReservationService.releaseSlots(
            assignment.getNodeId(), 
            assignment.getRequiredSlots(), 
            assignmentId
        );

        if (!releaseSuccess) {
            logger.error("Failed to release slots after task failure for assignment {}", assignmentId);
            // Continue with failure even if slot release fails
        }

        assignment.markFailed(errorMessage);
        
        logger.info("Assignment {} failed on node {}: {}", assignmentId, assignment.getNodeId(), errorMessage);
        return true;
    }

    /**
     * Check if a node has capacity for additional slots
     */
    public boolean hasCapacity(String nodeId, int requiredSlots) {
        Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
        if (!nodeOpt.isPresent()) {
            return false;
        }

        Node node = nodeOpt.get();
        return isNodeSuitable(node, new TaskAssignmentRequest("temp", requiredSlots, node.getServiceType()));
    }

    /**
     * Get cluster capacity summary
     */
    public ClusterCapacitySummary getClusterCapacity(String serviceType) {
        List<Node> nodes;
        if (serviceType != null && !serviceType.trim().isEmpty()) {
            nodes = nodeRepository.findActiveByServiceType(serviceType);
        } else {
            nodes = nodeRepository.findAll().stream()
                .filter(node -> NodeStatus.ACTIVE.equals(node.getStatus()))
                .collect(Collectors.toList());
        }

        // Filter out maintenance nodes
        nodes = nodes.stream()
            .filter(node -> !nodeRepository.isInMaintenanceMode(node.getNodeId()))
            .collect(Collectors.toList());

        int totalNodes = nodes.size();
        int totalSlots = 0;
        int freeSlots = 0;
        int assignedTasks = 0;

        for (Node node : nodes) {
            if (node.getCapacityMetrics() != null) {
                totalSlots += node.getCapacityMetrics().getTotalSlots();
                freeSlots += node.getCapacityMetrics().getFreeSlots();
            }
        }

        // Count active assignments
        assignedTasks = (int) taskAssignments.values().stream()
            .filter(assignment -> assignment.getStatus() == TaskAssignmentStatus.ASSIGNED ||
                                assignment.getStatus() == TaskAssignmentStatus.CONFIRMED ||
                                assignment.getStatus() == TaskAssignmentStatus.RUNNING)
            .count();

        return new ClusterCapacitySummary(totalNodes, totalSlots, freeSlots, assignedTasks);
    }

    /**
     * Data class for cluster capacity summary
     */
    public static class ClusterCapacitySummary {
        private final int totalNodes;
        private final int totalSlots;
        private final int freeSlots;
        private final int assignedTasks;
        private final double utilization;

        public ClusterCapacitySummary(int totalNodes, int totalSlots, int freeSlots, int assignedTasks) {
            this.totalNodes = totalNodes;
            this.totalSlots = totalSlots;
            this.freeSlots = freeSlots;
            this.assignedTasks = assignedTasks;
            this.utilization = totalSlots > 0 ? (double)(totalSlots - freeSlots) / totalSlots : 0.0;
        }

        // Getters
        public int getTotalNodes() { return totalNodes; }
        public int getTotalSlots() { return totalSlots; }
        public int getFreeSlots() { return freeSlots; }
        public int getUsedSlots() { return totalSlots - freeSlots; }
        public int getAssignedTasks() { return assignedTasks; }
        public double getUtilization() { return utilization; }
    }
}