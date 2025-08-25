package com.sds.coprocessor.model;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * Represents a task to be executed by a coprocessor
 */
public class Task {
    private String taskId;
    private int requiredSlots;
    private Duration estimatedDuration;
    private LocalDateTime createdAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private TaskStatus status;

    public Task() {
        this.createdAt = LocalDateTime.now();
        this.status = TaskStatus.PENDING;
    }

    public Task(String taskId, int requiredSlots, Duration estimatedDuration) {
        this();
        this.taskId = taskId;
        this.requiredSlots = requiredSlots;
        this.estimatedDuration = estimatedDuration;
    }

    // Getters and setters
    public String getTaskId() { return taskId; }
    public void setTaskId(String taskId) { this.taskId = taskId; }

    public int getRequiredSlots() { return requiredSlots; }
    public void setRequiredSlots(int requiredSlots) { this.requiredSlots = requiredSlots; }

    public Duration getEstimatedDuration() { return estimatedDuration; }
    public void setEstimatedDuration(Duration estimatedDuration) { this.estimatedDuration = estimatedDuration; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getStartedAt() { return startedAt; }
    public void setStartedAt(LocalDateTime startedAt) { this.startedAt = startedAt; }

    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }

    public TaskStatus getStatus() { return status; }
    public void setStatus(TaskStatus status) { this.status = status; }

    // Convenience methods
    public void markStarted() {
        this.startedAt = LocalDateTime.now();
        this.status = TaskStatus.RUNNING;
    }

    public void markCompleted() {
        this.completedAt = LocalDateTime.now();
        this.status = TaskStatus.COMPLETED;
    }

    public void markFailed() {
        this.status = TaskStatus.FAILED;
    }

    public Duration getActualDuration() {
        if (startedAt != null && completedAt != null) {
            return Duration.between(startedAt, completedAt);
        }
        return null;
    }

    public boolean isRunning() {
        return status == TaskStatus.RUNNING;
    }

    public boolean isCompleted() {
        return status == TaskStatus.COMPLETED;
    }
}