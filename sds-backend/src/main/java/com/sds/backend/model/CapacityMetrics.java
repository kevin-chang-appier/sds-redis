package com.sds.backend.model;

import java.time.LocalDateTime;

/**
 * Data model for node capacity and resource utilization metrics
 */
public class CapacityMetrics {
    private int freeSlots;
    private int totalSlots;
    private double cpuUsage;
    private double memoryUsage;
    private LocalDateTime lastUpdated;

    public CapacityMetrics() {
        this.lastUpdated = LocalDateTime.now();
    }

    public CapacityMetrics(int freeSlots, int totalSlots, double cpuUsage, double memoryUsage) {
        validateAndSet(freeSlots, totalSlots, cpuUsage, memoryUsage);
        this.lastUpdated = LocalDateTime.now();
    }

    // Getters and setters
    public int getFreeSlots() { return freeSlots; }
    public void setFreeSlots(int freeSlots) { 
        // Skip validation during deserialization if totalSlots is not set yet
        if (this.totalSlots > 0) {
            validateFreeSlots(freeSlots, this.totalSlots);
        }
        this.freeSlots = freeSlots;
        this.lastUpdated = LocalDateTime.now();
    }

    public int getTotalSlots() { return totalSlots; }
    public void setTotalSlots(int totalSlots) { 
        validateTotalSlots(totalSlots);
        this.totalSlots = totalSlots;
        // Re-validate freeSlots if it was set before totalSlots
        if (this.freeSlots > 0) {
            validateFreeSlots(this.freeSlots, totalSlots);
        }
    }

    public double getCpuUsage() { return cpuUsage; }
    public void setCpuUsage(double cpuUsage) { 
        validateCpuUsage(cpuUsage);
        this.cpuUsage = cpuUsage;
        this.lastUpdated = LocalDateTime.now();
    }

    public double getMemoryUsage() { return memoryUsage; }
    public void setMemoryUsage(double memoryUsage) { 
        validateMemoryUsage(memoryUsage);
        this.memoryUsage = memoryUsage;
        this.lastUpdated = LocalDateTime.now();
    }

    public LocalDateTime getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(LocalDateTime lastUpdated) { this.lastUpdated = lastUpdated; }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public int getUsedSlots() {
        return totalSlots - freeSlots;
    }

    @com.fasterxml.jackson.annotation.JsonIgnore
    public double getSlotUtilization() {
        return totalSlots > 0 ? (double) getUsedSlots() / totalSlots : 0.0;
    }

    /**
     * Validates all capacity metrics values
     */
    public void validate() {
        validateTotalSlots(this.totalSlots);
        validateFreeSlots(this.freeSlots, this.totalSlots);
        validateCpuUsage(this.cpuUsage);
        validateMemoryUsage(this.memoryUsage);
    }

    /**
     * Updates all metrics with validation
     */
    public void updateMetrics(int freeSlots, int totalSlots, double cpuUsage, double memoryUsage) {
        validateAndSet(freeSlots, totalSlots, cpuUsage, memoryUsage);
        this.lastUpdated = LocalDateTime.now();
    }

    private void validateAndSet(int freeSlots, int totalSlots, double cpuUsage, double memoryUsage) {
        validateTotalSlots(totalSlots);
        validateFreeSlots(freeSlots, totalSlots);
        validateCpuUsage(cpuUsage);
        validateMemoryUsage(memoryUsage);
        
        this.freeSlots = freeSlots;
        this.totalSlots = totalSlots;
        this.cpuUsage = cpuUsage;
        this.memoryUsage = memoryUsage;
    }

    private void validateTotalSlots(int totalSlots) {
        if (totalSlots < 0) {
            throw new IllegalArgumentException("Total slots cannot be negative: " + totalSlots);
        }
    }

    private void validateFreeSlots(int freeSlots, int totalSlots) {
        if (freeSlots < 0) {
            throw new IllegalArgumentException("Free slots cannot be negative: " + freeSlots);
        }
        if (freeSlots > totalSlots) {
            throw new IllegalArgumentException("Free slots (" + freeSlots + ") cannot exceed total slots (" + totalSlots + ")");
        }
    }

    private void validateCpuUsage(double cpuUsage) {
        if (cpuUsage < 0.0 || cpuUsage > 1.0) {
            throw new IllegalArgumentException("CPU usage must be between 0.0 and 1.0: " + cpuUsage);
        }
    }

    private void validateMemoryUsage(double memoryUsage) {
        if (memoryUsage < 0.0 || memoryUsage > 1.0) {
            throw new IllegalArgumentException("Memory usage must be between 0.0 and 1.0: " + memoryUsage);
        }
    }
}