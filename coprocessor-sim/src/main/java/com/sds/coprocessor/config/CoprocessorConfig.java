package com.sds.coprocessor.config;

import com.sds.client.config.SDSConfig;

/**
 * Configuration class for coprocessor simulation settings
 */
public class CoprocessorConfig {
    
    private int totalSlots = 40;
    private int minTaskSlots = 1;
    private int maxTaskSlots = 20;
    private int minTaskDurationSeconds = 2;
    private int maxTaskDurationSeconds = 10;
    private int taskGenerationIntervalSeconds = 5;
    private boolean autoGenerateTasks = true;
    private SDSConfig sdsConfig;
    
    public CoprocessorConfig() {
        this.sdsConfig = new SDSConfig("coprocessor")
            .withTotalSlots(totalSlots)
            .withFreeSlots(totalSlots);
    }
    
    public CoprocessorConfig(int totalSlots) {
        this.totalSlots = totalSlots;
        this.sdsConfig = new SDSConfig("coprocessor")
            .withTotalSlots(totalSlots)
            .withFreeSlots(totalSlots);
    }
    
    // Getters and setters
    public int getTotalSlots() { return totalSlots; }
    public void setTotalSlots(int totalSlots) { 
        this.totalSlots = totalSlots;
        if (sdsConfig != null) {
            sdsConfig.withTotalSlots(totalSlots).withFreeSlots(totalSlots);
        }
    }
    
    public int getMinTaskSlots() { return minTaskSlots; }
    public void setMinTaskSlots(int minTaskSlots) { this.minTaskSlots = minTaskSlots; }
    
    public int getMaxTaskSlots() { return maxTaskSlots; }
    public void setMaxTaskSlots(int maxTaskSlots) { this.maxTaskSlots = maxTaskSlots; }
    
    public int getMinTaskDurationSeconds() { return minTaskDurationSeconds; }
    public void setMinTaskDurationSeconds(int minTaskDurationSeconds) { 
        this.minTaskDurationSeconds = minTaskDurationSeconds; 
    }
    
    public int getMaxTaskDurationSeconds() { return maxTaskDurationSeconds; }
    public void setMaxTaskDurationSeconds(int maxTaskDurationSeconds) { 
        this.maxTaskDurationSeconds = maxTaskDurationSeconds; 
    }
    
    public int getTaskGenerationIntervalSeconds() { return taskGenerationIntervalSeconds; }
    public void setTaskGenerationIntervalSeconds(int taskGenerationIntervalSeconds) { 
        this.taskGenerationIntervalSeconds = taskGenerationIntervalSeconds; 
    }
    
    public boolean isAutoGenerateTasks() { return autoGenerateTasks; }
    public void setAutoGenerateTasks(boolean autoGenerateTasks) { this.autoGenerateTasks = autoGenerateTasks; }
    
    public SDSConfig getSdsConfig() { return sdsConfig; }
    public void setSdsConfig(SDSConfig sdsConfig) { this.sdsConfig = sdsConfig; }
    
    // Validation methods
    public void validate() {
        if (totalSlots <= 0) {
            throw new IllegalArgumentException("Total slots must be positive");
        }
        if (minTaskSlots <= 0 || maxTaskSlots <= 0) {
            throw new IllegalArgumentException("Task slot ranges must be positive");
        }
        if (minTaskSlots > maxTaskSlots) {
            throw new IllegalArgumentException("Min task slots cannot exceed max task slots");
        }
        if (maxTaskSlots > totalSlots) {
            throw new IllegalArgumentException("Max task slots cannot exceed total slots");
        }
        if (minTaskDurationSeconds <= 0 || maxTaskDurationSeconds <= 0) {
            throw new IllegalArgumentException("Task duration ranges must be positive");
        }
        if (minTaskDurationSeconds > maxTaskDurationSeconds) {
            throw new IllegalArgumentException("Min task duration cannot exceed max task duration");
        }
    }
}