package com.sds.backend.controller;

import com.sds.backend.dto.TaskAssignmentRequest;
import com.sds.backend.dto.TaskAssignmentResponse;
import com.sds.backend.model.TaskAssignment;
import com.sds.backend.model.TaskAssignmentStatus;
import com.sds.backend.service.TaskScheduler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


import java.util.List;
import java.util.Optional;

/**
 * REST controller for task scheduling and assignment operations
 */
@RestController
@RequestMapping("/api/v1/tasks")
public class TaskSchedulerController {
    private static final Logger logger = LoggerFactory.getLogger(TaskSchedulerController.class);

    @Autowired
    private TaskScheduler taskScheduler;

    /**
     * Assign a task to an available coprocessor node
     * POST /api/v1/tasks/assign
     */
    @PostMapping("/assign")
    public ResponseEntity<?> assignTask(@RequestBody TaskAssignmentRequest request) {
        try {
            logger.info("Received task assignment request for task: {}", request.getTaskId());
            
            TaskAssignmentResponse response = taskScheduler.assignTask(request);
            return ResponseEntity.ok(response);
            
        } catch (IllegalStateException e) {
            logger.warn("Task assignment failed: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse("INSUFFICIENT_CAPACITY", e.getMessage()));
                
        } catch (Exception e) {
            logger.error("Error assigning task: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse("ASSIGNMENT_ERROR", "Failed to assign task"));
        }
    }

    /**
     * Get all task assignments
     * GET /api/v1/tasks/assignments
     */
    @GetMapping("/assignments")
    public ResponseEntity<List<TaskAssignment>> getAllAssignments(
            @RequestParam(required = false) String nodeId,
            @RequestParam(required = false) String taskId,
            @RequestParam(required = false) TaskAssignmentStatus status) {
        
        try {
            List<TaskAssignment> assignments;
            
            if (nodeId != null && !nodeId.trim().isEmpty()) {
                assignments = taskScheduler.getAssignmentsForNode(nodeId);
            } else if (taskId != null && !taskId.trim().isEmpty()) {
                assignments = taskScheduler.getAssignmentsForTask(taskId);
            } else {
                assignments = taskScheduler.getAllAssignments();
            }

            // Filter by status if specified
            if (status != null) {
                assignments = assignments.stream()
                    .filter(assignment -> status.equals(assignment.getStatus()))
                    .collect(java.util.stream.Collectors.toList());
            }

            return ResponseEntity.ok(assignments);
            
        } catch (Exception e) {
            logger.error("Error retrieving assignments: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get a specific task assignment by ID
     * GET /api/v1/tasks/assignments/{assignmentId}
     */
    @GetMapping("/assignments/{assignmentId}")
    public ResponseEntity<?> getAssignment(@PathVariable String assignmentId) {
        try {
            Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
            
            if (assignment.isPresent()) {
                return ResponseEntity.ok(assignment.get());
            } else {
                return ResponseEntity.notFound().build();
            }
            
        } catch (Exception e) {
            logger.error("Error retrieving assignment {}: {}", assignmentId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Update task assignment status
     * PUT /api/v1/tasks/assignments/{assignmentId}/status
     */
    @PutMapping("/assignments/{assignmentId}/status")
    public ResponseEntity<?> updateAssignmentStatus(
            @PathVariable String assignmentId,
            @RequestBody StatusUpdateRequest request) {
        
        try {
            Optional<TaskAssignment> assignment = taskScheduler.getAssignment(assignmentId);
            
            if (!assignment.isPresent()) {
                return ResponseEntity.notFound().build();
            }

            taskScheduler.updateAssignmentStatus(assignmentId, request.getStatus(), request.getMessage());
            return ResponseEntity.ok().build();
            
        } catch (Exception e) {
            logger.error("Error updating assignment status {}: {}", assignmentId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Check if a node has capacity for additional slots
     * GET /api/v1/tasks/capacity/{nodeId}
     */
    @GetMapping("/capacity/{nodeId}")
    public ResponseEntity<?> checkNodeCapacity(
            @PathVariable String nodeId,
            @RequestParam int requiredSlots) {
        
        try {
            boolean hasCapacity = taskScheduler.hasCapacity(nodeId, requiredSlots);
            return ResponseEntity.ok(new CapacityCheckResponse(nodeId, requiredSlots, hasCapacity));
            
        } catch (Exception e) {
            logger.error("Error checking capacity for node {}: {}", nodeId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Get cluster capacity summary
     * GET /api/v1/tasks/cluster/capacity
     */
    @GetMapping("/cluster/capacity")
    public ResponseEntity<?> getClusterCapacity(@RequestParam(required = false) String serviceType) {
        try {
            TaskScheduler.ClusterCapacitySummary summary = taskScheduler.getClusterCapacity(serviceType);
            return ResponseEntity.ok(summary);
            
        } catch (Exception e) {
            logger.error("Error retrieving cluster capacity: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Confirm task assignment
     * POST /api/v1/tasks/assignments/{assignmentId}/confirm
     */
    @PostMapping("/assignments/{assignmentId}/confirm")
    public ResponseEntity<?> confirmAssignment(
            @PathVariable String assignmentId,
            @RequestBody(required = false) ConfirmationRequest request) {
        
        try {
            String message = request != null ? request.getMessage() : null;
            boolean success = taskScheduler.confirmAssignment(assignmentId, message);
            
            if (success) {
                return ResponseEntity.ok().build();
            } else {
                return ResponseEntity.badRequest()
                    .body(new ErrorResponse("CONFIRMATION_FAILED", "Failed to confirm assignment"));
            }
            
        } catch (Exception e) {
            logger.error("Error confirming assignment {}: {}", assignmentId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Rollback task assignment
     * POST /api/v1/tasks/assignments/{assignmentId}/rollback
     */
    @PostMapping("/assignments/{assignmentId}/rollback")
    public ResponseEntity<?> rollbackAssignment(
            @PathVariable String assignmentId,
            @RequestBody RollbackRequest request) {
        
        try {
            boolean success = taskScheduler.rollbackAssignment(assignmentId, request.getReason());
            
            if (success) {
                return ResponseEntity.ok().build();
            } else {
                return ResponseEntity.badRequest()
                    .body(new ErrorResponse("ROLLBACK_FAILED", "Failed to rollback assignment"));
            }
            
        } catch (Exception e) {
            logger.error("Error rolling back assignment {}: {}", assignmentId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Start task execution
     * POST /api/v1/tasks/assignments/{assignmentId}/start
     */
    @PostMapping("/assignments/{assignmentId}/start")
    public ResponseEntity<?> startTask(@PathVariable String assignmentId) {
        try {
            boolean success = taskScheduler.startTask(assignmentId);
            
            if (success) {
                return ResponseEntity.ok().build();
            } else {
                return ResponseEntity.badRequest()
                    .body(new ErrorResponse("START_FAILED", "Failed to start task"));
            }
            
        } catch (Exception e) {
            logger.error("Error starting task {}: {}", assignmentId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Complete task execution
     * POST /api/v1/tasks/assignments/{assignmentId}/complete
     */
    @PostMapping("/assignments/{assignmentId}/complete")
    public ResponseEntity<?> completeTask(@PathVariable String assignmentId) {
        try {
            boolean success = taskScheduler.completeAssignment(assignmentId);
            
            if (success) {
                return ResponseEntity.ok().build();
            } else {
                return ResponseEntity.badRequest()
                    .body(new ErrorResponse("COMPLETION_FAILED", "Failed to complete task"));
            }
            
        } catch (Exception e) {
            logger.error("Error completing task {}: {}", assignmentId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    /**
     * Fail task execution
     * POST /api/v1/tasks/assignments/{assignmentId}/fail
     */
    @PostMapping("/assignments/{assignmentId}/fail")
    public ResponseEntity<?> failTask(
            @PathVariable String assignmentId,
            @RequestBody FailureRequest request) {
        
        try {
            boolean success = taskScheduler.failAssignment(assignmentId, request.getErrorMessage());
            
            if (success) {
                return ResponseEntity.ok().build();
            } else {
                return ResponseEntity.badRequest()
                    .body(new ErrorResponse("FAILURE_FAILED", "Failed to mark task as failed"));
            }
            
        } catch (Exception e) {
            logger.error("Error failing task {}: {}", assignmentId, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    // Helper classes for request/response DTOs
    public static class StatusUpdateRequest {
        private TaskAssignmentStatus status;
        private String message;

        public TaskAssignmentStatus getStatus() { return status; }
        public void setStatus(TaskAssignmentStatus status) { this.status = status; }

        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }

    public static class CapacityCheckResponse {
        private String nodeId;
        private int requiredSlots;
        private boolean hasCapacity;

        public CapacityCheckResponse(String nodeId, int requiredSlots, boolean hasCapacity) {
            this.nodeId = nodeId;
            this.requiredSlots = requiredSlots;
            this.hasCapacity = hasCapacity;
        }

        public String getNodeId() { return nodeId; }
        public int getRequiredSlots() { return requiredSlots; }
        public boolean isHasCapacity() { return hasCapacity; }
    }

    public static class ErrorResponse {
        private String errorCode;
        private String message;

        public ErrorResponse(String errorCode, String message) {
            this.errorCode = errorCode;
            this.message = message;
        }

        public String getErrorCode() { return errorCode; }
        public String getMessage() { return message; }
    }

    public static class ConfirmationRequest {
        private String message;

        public String getMessage() { return message; }
        public void setMessage(String message) { this.message = message; }
    }

    public static class RollbackRequest {
        private String reason;

        public String getReason() { return reason; }
        public void setReason(String reason) { this.reason = reason; }
    }

    public static class FailureRequest {
        private String errorMessage;

        public String getErrorMessage() { return errorMessage; }
        public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    }
}