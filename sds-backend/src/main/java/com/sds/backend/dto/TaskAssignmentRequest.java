package com.sds.backend.dto;

/**
 * Request DTO for task assignment
 */
public class TaskAssignmentRequest {
    private String taskId;
    private Integer requiredSlots;
    private String serviceType;

    private String preferredNodeId; // Optional: specific node preference

    public TaskAssignmentRequest() {}

    public TaskAssignmentRequest(String taskId, Integer requiredSlots, String serviceType) {
        this.taskId = taskId;
        this.requiredSlots = requiredSlots;
        this.serviceType = serviceType;
    }

    // Getters and setters
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }

    public Integer getRequiredSlots() { return requiredSlots; }
    public void setRequiredSlots(Integer requiredSlots) { this.requiredSlots = requiredSlots; }

    public String getServiceType() { return serviceType; }
    public void setServiceType(String serviceType) { this.serviceType = serviceType; }

    public String getPreferredNodeId() { return preferredNodeId; }
    public void setPreferredNodeId(String preferredNodeId) { this.preferredNodeId = preferredNodeId; }
}