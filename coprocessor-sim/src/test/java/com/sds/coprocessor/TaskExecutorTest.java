package com.sds.coprocessor;

import com.sds.client.ServiceDiscoveryClient;
import com.sds.coprocessor.config.CoprocessorConfig;
import com.sds.coprocessor.model.Task;
import com.sds.coprocessor.model.TaskStatus;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for TaskExecutor concurrent task processing and simulation
 * Tests requirements 6.3, 6.4, 8.1, 8.2, 8.3, 8.4
 */
public class TaskExecutorTest {
    
    @Mock
    private ServiceDiscoveryClient mockSdsClient;
    
    private CoprocessorConfig config;
    private CoprocessorNode coprocessorNode;
    private TaskExecutor taskExecutor;
    
    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        
        // Configure for fast testing
        config = new CoprocessorConfig(20); // 20 total slots
        config.setMinTaskSlots(1);
        config.setMaxTaskSlots(10);
        config.setMinTaskDurationSeconds(1); // Shorter for testing
        config.setMaxTaskDurationSeconds(2);
        config.setTaskGenerationIntervalSeconds(1);
        config.setAutoGenerateTasks(false); // Disable auto-generation for most tests
        
        coprocessorNode = new CoprocessorNode(config, mockSdsClient);
        coprocessorNode.start();
        
        taskExecutor = new TaskExecutor(config, coprocessorNode);
    }
    
    @After
    public void tearDown() {
        if (taskExecutor != null) {
            taskExecutor.stop();
        }
        if (coprocessorNode != null) {
            coprocessorNode.stop();
        }
    }
    
    @Test
    public void testTaskExecutorStartStop() {
        assertFalse("TaskExecutor should not be running initially", taskExecutor.isRunning());
        
        taskExecutor.start();
        assertTrue("TaskExecutor should be running after start", taskExecutor.isRunning());
        
        taskExecutor.stop();
        assertFalse("TaskExecutor should not be running after stop", taskExecutor.isRunning());
        assertTrue("TaskExecutor should be shutdown", taskExecutor.isShutdown());
    }
    
    @Test
    public void testGenerateRandomTask() {
        taskExecutor.start();
        
        // Generate multiple tasks to test randomness
        List<Task> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Task task = taskExecutor.generateRandomTask();
            tasks.add(task);
            
            assertNotNull("Task should not be null", task);
            assertNotNull("Task ID should not be null", task.getTaskId());
            assertTrue("Task should require between 1 and 10 slots", 
                      task.getRequiredSlots() >= 1 && task.getRequiredSlots() <= 10);
            assertNotNull("Task should have estimated duration", task.getEstimatedDuration());
            assertEquals("Task should be in PENDING status", TaskStatus.PENDING, task.getStatus());
        }
        
        // Verify that we get different slot requirements (randomness test)
        boolean hasVariation = tasks.stream()
            .mapToInt(Task::getRequiredSlots)
            .distinct()
            .count() > 1;
        assertTrue("Generated tasks should have varying slot requirements", hasVariation);
    }
    
    @Test
    public void testSubmitTaskSuccess() throws Exception {
        taskExecutor.start();
        
        Task task = new Task("test-task", 5, Duration.ofSeconds(1));
        
        boolean submitted = taskExecutor.submitTask(task);
        
        assertTrue("Task should be submitted successfully", submitted);
        assertEquals("Coprocessor should have reduced free slots", 15, coprocessorNode.getFreeSlots());
        assertEquals("Coprocessor should have one running task", 1, coprocessorNode.getRunningTaskCount());
        
        // Wait for task to complete
        Thread.sleep(2000);
        
        assertEquals("Task should be completed", TaskStatus.COMPLETED, task.getStatus());
        assertEquals("Free slots should be restored", 20, coprocessorNode.getFreeSlots());
        assertEquals("No tasks should be running", 0, coprocessorNode.getRunningTaskCount());
    }
    
    @Test
    public void testSubmitTaskInsufficientCapacity() throws Exception {
        taskExecutor.start();
        
        // Create a task requiring more slots than available
        Task task = new Task("large-task", 25, Duration.ofSeconds(1));
        
        boolean submitted = taskExecutor.submitTask(task);
        
        assertFalse("Task should be rejected", submitted);
        assertEquals("Free slots should remain unchanged", 20, coprocessorNode.getFreeSlots());
        assertEquals("No tasks should be running", 0, coprocessorNode.getRunningTaskCount());
        assertEquals("Task should remain in PENDING status", TaskStatus.PENDING, task.getStatus());
    }
    
    @Test
    public void testConcurrentTaskExecution() throws Exception {
        taskExecutor.start();
        
        // Submit multiple tasks concurrently
        List<Task> tasks = new ArrayList<>();
        List<Future<Void>> futures = new ArrayList<>();
        
        for (int i = 0; i < 4; i++) {
            Task task = new Task("concurrent-task-" + i, 4, Duration.ofSeconds(1));
            tasks.add(task);
            
            boolean submitted = taskExecutor.submitTask(task);
            assertTrue("Task " + i + " should be submitted", submitted);
        }
        
        // All tasks should be running
        assertEquals("All slots should be used", 4, coprocessorNode.getFreeSlots());
        assertEquals("Should have 4 running tasks", 4, coprocessorNode.getRunningTaskCount());
        
        // Wait for all tasks to complete
        Thread.sleep(3000);
        
        // Verify all tasks completed
        for (Task task : tasks) {
            assertEquals("Task should be completed", TaskStatus.COMPLETED, task.getStatus());
            assertNotNull("Task should have actual duration", task.getActualDuration());
        }
        
        assertEquals("All slots should be free", 20, coprocessorNode.getFreeSlots());
        assertEquals("No tasks should be running", 0, coprocessorNode.getRunningTaskCount());
    }
    
    @Test
    public void testTaskExecutionSimulation() throws Exception {
        taskExecutor.start();
        
        Task task = new Task("simulation-task", 3, Duration.ofSeconds(1));
        long startTime = System.currentTimeMillis();
        
        boolean submitted = taskExecutor.submitTask(task);
        assertTrue("Task should be submitted", submitted);
        
        // Wait for task to complete
        while (task.getStatus() != TaskStatus.COMPLETED && task.getStatus() != TaskStatus.FAILED) {
            Thread.sleep(100);
        }
        
        long endTime = System.currentTimeMillis();
        long actualDurationMs = endTime - startTime;
        
        assertEquals("Task should be completed", TaskStatus.COMPLETED, task.getStatus());
        assertNotNull("Task should have started time", task.getStartedAt());
        assertNotNull("Task should have completed time", task.getCompletedAt());
        assertNotNull("Task should have actual duration", task.getActualDuration());
        
        // Verify duration is within expected range (1-2 seconds + some buffer for test execution)
        assertTrue("Task should take at least 1 second", actualDurationMs >= 1000);
        assertTrue("Task should take at most 3 seconds (including test overhead)", actualDurationMs <= 3000);
    }
    
    @Test
    public void testSubmitTaskWhenStopped() throws Exception {
        // Don't start the task executor
        Task task = new Task("stopped-task", 5, Duration.ofSeconds(1));
        
        boolean submitted = taskExecutor.submitTask(task);
        
        assertFalse("Task should be rejected when executor is stopped", submitted);
        assertEquals("Task should remain in PENDING status", TaskStatus.PENDING, task.getStatus());
    }
    
    @Test
    public void testExecuteTaskDirectly() throws Exception {
        taskExecutor.start();
        
        // Accept task manually first
        Task task = new Task("direct-task", 5, Duration.ofSeconds(1));
        assertTrue("Task should be accepted", coprocessorNode.acceptTask(task));
        
        // Execute task directly
        Future<Void> future = taskExecutor.executeTask(task);
        
        assertNotNull("Future should not be null", future);
        
        // Wait for completion
        future.get(5, TimeUnit.SECONDS);
        
        assertEquals("Task should be completed", TaskStatus.COMPLETED, task.getStatus());
        assertEquals("Slots should be released", 20, coprocessorNode.getFreeSlots());
    }
    
    @Test
    public void testTaskFailureHandling() throws Exception {
        taskExecutor.start();
        
        // Create a task and accept it
        Task task = new Task("failure-task", 5, Duration.ofSeconds(1));
        assertTrue("Task should be accepted", coprocessorNode.acceptTask(task));
        
        // Execute task and then interrupt the executor to simulate failure
        Future<Void> future = taskExecutor.executeTask(task);
        
        // Cancel the future to simulate interruption
        future.cancel(true);
        
        // Wait a bit for cleanup - but not too long to avoid test hanging
        Thread.sleep(200);
        
        // Stop the executor and coprocessor node to force cleanup
        taskExecutor.stop();
        coprocessorNode.stop();
        
        // Slots should be released after forced cleanup
        assertEquals("Slots should be released on failure", 20, coprocessorNode.getFreeSlots());
    }
    
    @Test
    public void testAutomaticTaskGeneration() throws Exception {
        // Enable auto-generation for this test
        config.setAutoGenerateTasks(true);
        config.setTaskGenerationIntervalSeconds(1);
        
        TaskExecutor autoTaskExecutor = new TaskExecutor(config, coprocessorNode);
        autoTaskExecutor.start();
        
        try {
            // Wait for some automatic task generation
            Thread.sleep(3000);
            
            // Should have generated and possibly executed some tasks
            // Note: Some tasks might be rejected due to capacity, so we just verify the system is working
            assertTrue("TaskExecutor should be running", autoTaskExecutor.isRunning());
            
            // Verify capacity reporting was called (tasks were attempted)
            verify(mockSdsClient, atLeastOnce()).updateCapacity(any());
            
        } finally {
            autoTaskExecutor.stop();
        }
    }
    
    @Test
    public void testTaskExecutorGracefulShutdown() throws Exception {
        taskExecutor.start();
        
        // Submit a shorter task to avoid test timeout
        Task shortTask = new Task("short-task", 5, Duration.ofSeconds(1));
        taskExecutor.submitTask(shortTask);
        
        // Verify task is running
        assertEquals("Task should be running", 1, coprocessorNode.getRunningTaskCount());
        
        // Stop executor (should wait for task to complete)
        long stopStartTime = System.currentTimeMillis();
        taskExecutor.stop();
        long stopEndTime = System.currentTimeMillis();
        
        // Verify slots were released (task may complete or be forced to stop)
        assertEquals("All slots should be free", 20, coprocessorNode.getFreeSlots());
        assertEquals("No tasks should be running", 0, coprocessorNode.getRunningTaskCount());
        
        // Stop should have taken some time (either for completion or timeout)
        long stopDuration = stopEndTime - stopStartTime;
        assertTrue("Stop should have taken some time", stopDuration >= 100);
    }
    
    @Test
    public void testRandomTaskSlotDistribution() {
        taskExecutor.start();
        
        // Generate many tasks and verify slot distribution
        int[] slotCounts = new int[11]; // Index 0 unused, 1-10 for slot counts
        
        for (int i = 0; i < 100; i++) {
            Task task = taskExecutor.generateRandomTask();
            int slots = task.getRequiredSlots();
            assertTrue("Slots should be in valid range", slots >= 1 && slots <= 10);
            slotCounts[slots]++;
        }
        
        // Verify we have some distribution across different slot counts
        int nonZeroSlotCounts = 0;
        for (int i = 1; i <= 10; i++) {
            if (slotCounts[i] > 0) {
                nonZeroSlotCounts++;
            }
        }
        
        assertTrue("Should have tasks with different slot requirements", nonZeroSlotCounts >= 3);
    }
}