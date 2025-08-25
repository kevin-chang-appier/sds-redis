package com.sds.client.model;

import java.time.LocalDateTime;

/**
 * Client-side representation of capacity metrics
 */
public class ClientCapacityMetrics {
    private int freeSlots;
    private int totalSlots;
    private double cpuUsage;
    private double memoryUsage;
    private LocalDateTime lastUpdated;

    public ClientCapacityMetrics() {
        this.lastUpdated = LocalDateTime.now();
    }

    public ClientCapacityMetrics(int freeSlots, int totalSlots, double cpuUsage, double memoryUsage) {
        this.freeSlots = freeSlots;
        this.totalSlots = totalSlots;
        this.cpuUsage = cpuUsage;
        this.memoryUsage = memoryUsage;
        this.lastUpdated = LocalDateTime.now();
    }

    // Getters and setters
    public int getFreeSlots() { return freeSlots; }
    public void setFreeSlots(int freeSlots) { 
        this.freeSlots = freeSlots;
        this.lastUpdated = LocalDateTime.now();
    }

    public int getTotalSlots() { return totalSlots; }
    public void setTotalSlots(int totalSlots) { this.totalSlots = totalSlots; }

    public double getCpuUsage() { return cpuUsage; }
    public void setCpuUsage(double cpuUsage) { 
        this.cpuUsage = cpuUsage;
        this.lastUpdated = LocalDateTime.now();
    }

    public double getMemoryUsage() { return memoryUsage; }
    public void setMemoryUsage(double memoryUsage) { 
        this.memoryUsage = memoryUsage;
        this.lastUpdated = LocalDateTime.now();
    }

    public LocalDateTime getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(LocalDateTime lastUpdated) { this.lastUpdated = lastUpdated; }

    public int getUsedSlots() {
        return totalSlots - freeSlots;
    }

    public double getSlotUtilization() {
        return totalSlots > 0 ? (double) getUsedSlots() / totalSlots : 0.0;
    }

    public boolean hasAvailableSlots(int requiredSlots) {
        return freeSlots >= requiredSlots;
    }
}