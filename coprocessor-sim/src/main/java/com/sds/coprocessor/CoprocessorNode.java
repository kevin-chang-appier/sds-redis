package com.sds.coprocessor;

import com.sds.client.ServiceDiscoveryClient;
import com.sds.client.model.ClientCapacityMetrics;
import com.sds.coprocessor.config.CoprocessorConfig;
import com.sds.coprocessor.model.Task;
import com.sds.coprocessor.model.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * CoprocessorNode manages slot-based capacity and task execution
 * Implements requirements 6.1, 6.2, 6.5 for slot-based capacity management
 */
public class CoprocessorNode {
    
    private static final Logger logger = LoggerFactory.getLogger(CoprocessorNode.class);
    
    private final CoprocessorConfig config;
    private final ServiceDiscoveryClient sdsClient;
    private final AtomicInteger freeSlots;
    private final int totalSlots;
    private final ConcurrentHashMap<String, Task> runningTasks;
    private final ReentrantLock slotLock;
    private volatile boolean running;
    
    public CoprocessorNode(CoprocessorConfig config, ServiceDiscoveryClient sdsClient) {
        this.config = config;
        this.sdsClient = sdsClient;
        this.totalSlots = config.getTotalSlots();
        this.freeSlots = new AtomicInteger(totalSlots);
        this.runningTasks = new ConcurrentHashMap<>();
        this.slotLock = new ReentrantLock();
        this.running = false;
        
        logger.info("CoprocessorNode initialized with {} total slots", totalSlots);
    }
    
    /**
     * Starts the coprocessor node
     */
    public void start() {
        if (running) {
            logger.warn("CoprocessorNode is already running");
            return;
        }
        
        running = true;
        logger.info("CoprocessorNode started with {} free slots", freeSlots.get());
    }
    
    /**
     * Stops the coprocessor node and waits for running tasks to complete
     */
    public void stop() {
        if (!running) {
            return;
        }
        
        running = false;
        logger.info("CoprocessorNode stopping, waiting for {} running tasks to complete", 
                   runningTasks.size());
        
        // Wait for all running tasks to complete with timeout
        long stopStartTime = System.currentTimeMillis();
        long maxWaitTimeMs = 10000; // 10 seconds timeout
        
        while (!runningTasks.isEmpty()) {
            try {
                Thread.sleep(100);
                
                // Check for timeout
                if (System.currentTimeMillis() - stopStartTime > maxWaitTimeMs) {
                    logger.warn("Timeout waiting for {} tasks to complete, forcing shutdown", 
                               runningTasks.size());
                    break;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                logger.warn("Interrupted while waiting for tasks to complete");
                break;
            }
        }
        
        // Force cleanup of any remaining tasks
        if (!runningTasks.isEmpty()) {
            logger.warn("Forcibly clearing {} remaining tasks", runningTasks.size());
            runningTasks.clear();
            freeSlots.set(totalSlots);
        }
        
        logger.info("CoprocessorNode stopped");
    }
    
    /**
     * Attempts to accept a task for execution
     * Implements requirement 6.5: Accept new tasks only if sufficient free slots are available
     * 
     * @param task The task to accept
     * @return true if task was accepted, false if insufficient slots
     */
    public boolean acceptTask(Task task) {
        if (!running) {
            logger.debug("Cannot accept task {}: CoprocessorNode is not running", task.getTaskId());
            return false;
        }
        
        if (task.getRequiredSlots() <= 0) {
            logger.warn("Cannot accept task {}: Invalid slot requirement {}", 
                       task.getTaskId(), task.getRequiredSlots());
            return false;
        }
        
        slotLock.lock();
        try {
            int currentFreeSlots = freeSlots.get();
            
            if (currentFreeSlots >= task.getRequiredSlots()) {
                // Reserve slots for the task
                int newFreeSlots = freeSlots.addAndGet(-task.getRequiredSlots());
                runningTasks.put(task.getTaskId(), task);
                
                logger.info("Accepted task {} requiring {} slots. Free slots: {} -> {}", 
                           task.getTaskId(), task.getRequiredSlots(), currentFreeSlots, newFreeSlots);
                
                // Report updated capacity to SDS
                reportCapacityUpdate();
                
                return true;
            } else {
                logger.debug("Cannot accept task {}: Insufficient slots (required: {}, available: {})", 
                            task.getTaskId(), task.getRequiredSlots(), currentFreeSlots);
                return false;
            }
        } finally {
            slotLock.unlock();
        }
    }
    
    /**
     * Releases slots when a task completes
     * Implements requirement 6.4: Release consumed slots and report updated capacity
     * 
     * @param taskId The ID of the completed task
     */
    public void releaseTask(String taskId) {
        Task task = runningTasks.remove(taskId);
        if (task == null) {
            logger.warn("Attempted to release unknown task: {}", taskId);
            return;
        }
        
        slotLock.lock();
        try {
            int previousFreeSlots = freeSlots.get();
            int newFreeSlots = freeSlots.addAndGet(task.getRequiredSlots());
            
            logger.info("Released task {} with {} slots. Free slots: {} -> {}", 
                       taskId, task.getRequiredSlots(), previousFreeSlots, newFreeSlots);
            
            // Report updated capacity to SDS
            reportCapacityUpdate();
            
        } finally {
            slotLock.unlock();
        }
    }
    
    /**
     * Reports current capacity metrics to the SDS
     */
    private void reportCapacityUpdate() {
        try {
            ClientCapacityMetrics metrics = new ClientCapacityMetrics();
            metrics.setTotalSlots(totalSlots);
            metrics.setFreeSlots(freeSlots.get());
            
            sdsClient.updateCapacity(metrics);
            
            logger.debug("Reported capacity update: {}/{} free slots", 
                        freeSlots.get(), totalSlots);
        } catch (Exception e) {
            logger.error("Failed to report capacity update", e);
        }
    }
    
    // Getters for monitoring and testing
    
    public int getTotalSlots() {
        return totalSlots;
    }
    
    public int getFreeSlots() {
        return freeSlots.get();
    }
    
    public int getUsedSlots() {
        return totalSlots - freeSlots.get();
    }
    
    public int getRunningTaskCount() {
        return runningTasks.size();
    }
    
    public boolean isRunning() {
        return running;
    }
    
    public boolean hasCapacityFor(int requiredSlots) {
        return freeSlots.get() >= requiredSlots;
    }
    
    /**
     * Gets a copy of the current running tasks (for monitoring/testing)
     */
    public ConcurrentHashMap<String, Task> getRunningTasks() {
        return new ConcurrentHashMap<>(runningTasks);
    }
}