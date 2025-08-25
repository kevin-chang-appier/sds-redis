package com.sds.backend.model;

import java.time.LocalDateTime;

/**
 * Represents a task assignment to a specific node
 */
public class TaskAssignment {
    private String assignmentId;
    private String taskId;
    private String nodeId;
    private int requiredSlots;
    private TaskAssignmentStatus status;
    private LocalDateTime assignedAt;
    private LocalDateTime confirmedAt;
    private LocalDateTime completedAt;
    private String errorMessage;

    public TaskAssignment() {
        this.assignedAt = LocalDateTime.now();
        this.status = TaskAssignmentStatus.ASSIGNED;
    }

    public TaskAssignment(String assignmentId, String taskId, String nodeId, int requiredSlots) {
        this();
        this.assignmentId = assignmentId;
        this.taskId = taskId;
        this.nodeId = nodeId;
        this.requiredSlots = requiredSlots;
    }

    // Getters and setters
    public String getAssignmentId() { return assignmentId; }
    public void setAssignmentId(String assignmentId) { this.assignmentId = assignmentId; }

    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }

    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }

    public int getRequiredSlots() { return requiredSlots; }
    public void setRequiredSlots(int requiredSlots) { this.requiredSlots = requiredSlots; }

    public TaskAssignmentStatus getStatus() { return status; }
    public void setStatus(TaskAssignmentStatus status) { this.status = status; }

    public LocalDateTime getAssignedAt() { return assignedAt; }
    public void setAssignedAt(LocalDateTime assignedAt) { this.assignedAt = assignedAt; }

    public LocalDateTime getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(LocalDateTime confirmedAt) { this.confirmedAt = confirmedAt; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }

    // Convenience methods
    public void markConfirmed() {
        this.confirmedAt = LocalDateTime.now();
        this.status = TaskAssignmentStatus.CONFIRMED;
    }

    public void markCompleted() {
        this.completedAt = LocalDateTime.now();
        this.status = TaskAssignmentStatus.COMPLETED;
    }

    public void markFailed(String errorMessage) {
        this.status = TaskAssignmentStatus.FAILED;
        this.errorMessage = errorMessage;
    }

    public void markRolledBack(String reason) {
        this.status = TaskAssignmentStatus.ROLLED_BACK;
        this.errorMessage = reason;
    }
}