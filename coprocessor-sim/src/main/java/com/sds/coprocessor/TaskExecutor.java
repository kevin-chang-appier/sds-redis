package com.sds.coprocessor;

import com.sds.coprocessor.config.CoprocessorConfig;
import com.sds.coprocessor.model.Task;
import com.sds.coprocessor.model.TaskStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TaskExecutor handles concurrent task processing and simulation
 * Implements requirements 6.3, 6.4, 8.1, 8.2, 8.3, 8.4
 */
public class TaskExecutor {
    
    private static final Logger logger = LoggerFactory.getLogger(TaskExecutor.class);
    
    private final CoprocessorConfig config;
    private final CoprocessorNode coprocessorNode;
    private final ExecutorService taskExecutorService;
    private final ScheduledExecutorService taskGeneratorService;
    private final Random random;
    private final AtomicBoolean running;
    
    public TaskExecutor(CoprocessorConfig config, CoprocessorNode coprocessorNode) {
        this.config = config;
        this.coprocessorNode = coprocessorNode;
        this.taskExecutorService = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "TaskExecutor-" + System.currentTimeMillis());
            t.setDaemon(true);
            return t;
        });
        this.taskGeneratorService = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "TaskGenerator");
            t.setDaemon(true);
            return t;
        });
        this.random = new Random();
        this.running = new AtomicBoolean(false);
    }
    
    /**
     * Starts the task executor and optional automatic task generation
     */
    public void start() {
        if (running.getAndSet(true)) {
            logger.warn("TaskExecutor is already running");
            return;
        }
        
        logger.info("TaskExecutor started");
        
        if (config.isAutoGenerateTasks()) {
            startAutomaticTaskGeneration();
        }
    }
    
    /**
     * Stops the task executor and waits for running tasks to complete
     */
    public void stop() {
        if (!running.getAndSet(false)) {
            return;
        }
        
        logger.info("TaskExecutor stopping...");
        
        // Stop task generation
        taskGeneratorService.shutdown();
        
        // Stop accepting new tasks and wait for existing ones to complete
        taskExecutorService.shutdown();
        
        try {
            if (!taskExecutorService.awaitTermination(5, TimeUnit.SECONDS)) {
                logger.warn("Task executor did not terminate gracefully, forcing shutdown");
                taskExecutorService.shutdownNow();
                // Give it one more chance after force shutdown
                if (!taskExecutorService.awaitTermination(2, TimeUnit.SECONDS)) {
                    logger.error("Task executor failed to terminate even after force shutdown");
                }
            }
            
            if (!taskGeneratorService.awaitTermination(2, TimeUnit.SECONDS)) {
                taskGeneratorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.warn("Interrupted while waiting for task executor to stop");
            // Force shutdown on interruption
            taskExecutorService.shutdownNow();
            taskGeneratorService.shutdownNow();
        }
        
        logger.info("TaskExecutor stopped");
    }
    
    /**
     * Executes a task asynchronously
     * Implements requirement 6.3: Report updated free slots on task start
     * Implements requirement 6.4: Report updated capacity on task completion
     * 
     * @param task The task to execute
     * @return Future representing the task execution
     */
    public Future<Void> executeTask(Task task) {
        if (!running.get()) {
            throw new IllegalStateException("TaskExecutor is not running");
        }
        
        return taskExecutorService.submit(() -> {
            try {
                // Mark task as started
                task.markStarted();
                logger.info("Started executing task {} requiring {} slots", 
                           task.getTaskId(), task.getRequiredSlots());
                
                // Simulate task execution with random duration
                simulateTaskExecution(task);
                
                // Mark task as completed
                task.markCompleted();
                logger.info("Completed task {} in {} ms", 
                           task.getTaskId(), 
                           task.getActualDuration() != null ? task.getActualDuration().toMillis() : "unknown");
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                task.markFailed();
                logger.warn("Task {} was interrupted", task.getTaskId());
            } catch (Exception e) {
                task.markFailed();
                logger.error("Task {} failed with error", task.getTaskId(), e);
            } finally {
                // Always release slots when task completes (success or failure)
                coprocessorNode.releaseTask(task.getTaskId());
            }
            
            return null;
        });
    }
    
    /**
     * Simulates task execution with random sleep duration
     * Implements requirement 8.2: Sleep for random duration between 2 and 10 seconds
     * 
     * @param task The task being simulated
     * @throws InterruptedException if the thread is interrupted during simulation
     */
    private void simulateTaskExecution(Task task) throws InterruptedException {
        // Generate random duration between min and max configured seconds
        int minSeconds = config.getMinTaskDurationSeconds();
        int maxSeconds = config.getMaxTaskDurationSeconds();
        int durationSeconds = minSeconds + random.nextInt(maxSeconds - minSeconds + 1);
        
        Duration actualDuration = Duration.ofSeconds(durationSeconds);
        
        logger.debug("Simulating task {} execution for {} seconds", 
                    task.getTaskId(), durationSeconds);
        
        // Sleep to simulate work
        Thread.sleep(actualDuration.toMillis());
    }
    
    /**
     * Generates a random task with slot requirements between 1 and 20
     * Implements requirement 8.1: Randomly generate slot requirements between 1 and 20
     * 
     * @return A new task with random slot requirements
     */
    public Task generateRandomTask() {
        int minSlots = config.getMinTaskSlots();
        int maxSlots = config.getMaxTaskSlots();
        int requiredSlots = minSlots + random.nextInt(maxSlots - minSlots + 1);
        
        // Generate estimated duration (actual will be random during execution)
        int estimatedSeconds = (config.getMinTaskDurationSeconds() + config.getMaxTaskDurationSeconds()) / 2;
        Duration estimatedDuration = Duration.ofSeconds(estimatedSeconds);
        
        String taskId = "task-" + UUID.randomUUID().toString().substring(0, 8);
        
        Task task = new Task(taskId, requiredSlots, estimatedDuration);
        
        logger.debug("Generated random task {} requiring {} slots", taskId, requiredSlots);
        
        return task;
    }
    
    /**
     * Submits a task for execution if the coprocessor has capacity
     * 
     * @param task The task to submit
     * @return true if task was accepted and submitted, false otherwise
     */
    public boolean submitTask(Task task) {
        if (!running.get()) {
            logger.debug("Cannot submit task {}: TaskExecutor is not running", task.getTaskId());
            return false;
        }
        
        // Try to accept the task (reserves slots)
        if (coprocessorNode.acceptTask(task)) {
            // Task was accepted, now execute it
            executeTask(task);
            return true;
        } else {
            logger.debug("Task {} rejected due to insufficient capacity", task.getTaskId());
            return false;
        }
    }
    
    /**
     * Starts automatic task generation at configured intervals
     */
    private void startAutomaticTaskGeneration() {
        int intervalSeconds = config.getTaskGenerationIntervalSeconds();
        
        logger.info("Starting automatic task generation every {} seconds", intervalSeconds);
        
        taskGeneratorService.scheduleAtFixedRate(() -> {
            if (!running.get()) {
                return;
            }
            
            try {
                Task randomTask = generateRandomTask();
                boolean submitted = submitTask(randomTask);
                
                if (submitted) {
                    logger.info("Auto-generated and submitted task {} requiring {} slots", 
                               randomTask.getTaskId(), randomTask.getRequiredSlots());
                } else {
                    logger.debug("Auto-generated task {} could not be submitted (insufficient capacity)", 
                                randomTask.getTaskId());
                }
            } catch (Exception e) {
                logger.error("Error during automatic task generation", e);
            }
        }, intervalSeconds, intervalSeconds, TimeUnit.SECONDS);
    }
    
    // Getters for monitoring and testing
    
    public boolean isRunning() {
        return running.get();
    }
    
    public boolean isShutdown() {
        return taskExecutorService.isShutdown();
    }
    
    public boolean isTerminated() {
        return taskExecutorService.isTerminated();
    }
}