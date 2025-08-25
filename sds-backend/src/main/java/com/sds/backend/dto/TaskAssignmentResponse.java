package com.sds.backend.dto;

import com.sds.backend.model.TaskAssignment;
import com.sds.backend.model.TaskAssignmentStatus;

import java.time.LocalDateTime;

/**
 * Response DTO for task assignment
 */
public class TaskAssignmentResponse {
    private String assignmentId;
    private String taskId;
    private String nodeId;
    private String nodeHostname;
    private String nodeIpAddress;
    private int requiredSlots;
    private TaskAssignmentStatus status;
    private LocalDateTime assignedAt;
    private String message;

    public TaskAssignmentResponse() {}

    public TaskAssignmentResponse(TaskAssignment assignment, String nodeHostname, String nodeIpAddress) {
        this.assignmentId = assignment.getAssignmentId();
        this.taskId = assignment.getTaskId();
        this.nodeId = assignment.getNodeId();
        this.nodeHostname = nodeHostname;
        this.nodeIpAddress = nodeIpAddress;
        this.requiredSlots = assignment.getRequiredSlots();
        this.status = assignment.getStatus();
        this.assignedAt = assignment.getAssignedAt();
    }

    // Getters and setters
    public String getAssignmentId() { return assignmentId; }
    public void setAssignmentId(String assignmentId) { this.assignmentId = assignmentId; }

    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }

    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }

    public String getNodeHostname() { return nodeHostname; }
    public void setNodeHostname(String nodeHostname) { this.nodeHostname = nodeHostname; }

    public String getNodeIpAddress() { return nodeIpAddress; }
    public void setNodeIpAddress(String nodeIpAddress) { this.nodeIpAddress = nodeIpAddress; }

    public int getRequiredSlots() { return requiredSlots; }
    public void setRequiredSlots(int requiredSlots) { this.requiredSlots = requiredSlots; }

    public TaskAssignmentStatus getStatus() { return status; }
    public void setStatus(TaskAssignmentStatus status) { this.status = status; }

    public LocalDateTime getAssignedAt() { return assignedAt; }
    public void setAssignedAt(LocalDateTime assignedAt) { this.assignedAt = assignedAt; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
}