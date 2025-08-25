package com.sds.coprocessor;

import com.sds.client.ServiceDiscoveryClient;
import com.sds.client.model.ClientCapacityMetrics;
import com.sds.coprocessor.config.CoprocessorConfig;
import com.sds.coprocessor.model.Task;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Duration;
import java.util.UUID;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for CoprocessorNode slot management and task acceptance logic
 * Tests requirements 6.1, 6.2, 6.5
 */
public class CoprocessorNodeTest {
    
    @Mock
    private ServiceDiscoveryClient mockSdsClient;
    
    private CoprocessorConfig config;
    private CoprocessorNode coprocessorNode;
    
    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        
        config = new CoprocessorConfig(40); // 40 total slots
        coprocessorNode = new CoprocessorNode(config, mockSdsClient);
        coprocessorNode.start();
    }
    
    @Test
    public void testInitialState() {
        assertEquals("Total slots should match config", 40, coprocessorNode.getTotalSlots());
        assertEquals("All slots should be free initially", 40, coprocessorNode.getFreeSlots());
        assertEquals("No slots should be used initially", 0, coprocessorNode.getUsedSlots());
        assertEquals("No tasks should be running initially", 0, coprocessorNode.getRunningTaskCount());
        assertTrue("CoprocessorNode should be running", coprocessorNode.isRunning());
    }
    
    @Test
    public void testAcceptTaskWithSufficientSlots() throws Exception {
        // Create a task requiring 10 slots
        Task task = createTask("task-1", 10);
        
        // Accept the task
        boolean accepted = coprocessorNode.acceptTask(task);
        
        assertTrue("Task should be accepted", accepted);
        assertEquals("Free slots should be reduced", 30, coprocessorNode.getFreeSlots());
        assertEquals("Used slots should increase", 10, coprocessorNode.getUsedSlots());
        assertEquals("Running task count should increase", 1, coprocessorNode.getRunningTaskCount());
        
        // Verify capacity update was reported
        ArgumentCaptor<ClientCapacityMetrics> metricsCaptor = ArgumentCaptor.forClass(ClientCapacityMetrics.class);
        verify(mockSdsClient).updateCapacity(metricsCaptor.capture());
        
        ClientCapacityMetrics reportedMetrics = metricsCaptor.getValue();
        assertEquals("Reported total slots should match", 40, reportedMetrics.getTotalSlots());
        assertEquals("Reported free slots should match", 30, reportedMetrics.getFreeSlots());
    }
    
    @Test
    public void testAcceptTaskWithInsufficientSlots() throws Exception {
        // Create a task requiring more slots than available
        Task task = createTask("task-1", 50);
        
        // Attempt to accept the task
        boolean accepted = coprocessorNode.acceptTask(task);
        
        assertFalse("Task should be rejected", accepted);
        assertEquals("Free slots should remain unchanged", 40, coprocessorNode.getFreeSlots());
        assertEquals("Used slots should remain zero", 0, coprocessorNode.getUsedSlots());
        assertEquals("Running task count should remain zero", 0, coprocessorNode.getRunningTaskCount());
        
        // Verify no capacity update was reported
        verify(mockSdsClient, never()).updateCapacity(any());
    }
    
    @Test
    public void testAcceptMultipleTasks() throws Exception {
        // Accept first task (10 slots)
        Task task1 = createTask("task-1", 10);
        assertTrue("First task should be accepted", coprocessorNode.acceptTask(task1));
        assertEquals("Free slots after first task", 30, coprocessorNode.getFreeSlots());
        
        // Accept second task (15 slots)
        Task task2 = createTask("task-2", 15);
        assertTrue("Second task should be accepted", coprocessorNode.acceptTask(task2));
        assertEquals("Free slots after second task", 15, coprocessorNode.getFreeSlots());
        
        // Accept third task (15 slots) - should succeed
        Task task3 = createTask("task-3", 15);
        assertTrue("Third task should be accepted", coprocessorNode.acceptTask(task3));
        assertEquals("Free slots after third task", 0, coprocessorNode.getFreeSlots());
        assertEquals("All slots should be used", 40, coprocessorNode.getUsedSlots());
        assertEquals("Should have 3 running tasks", 3, coprocessorNode.getRunningTaskCount());
        
        // Attempt fourth task (1 slot) - should fail
        Task task4 = createTask("task-4", 1);
        assertFalse("Fourth task should be rejected", coprocessorNode.acceptTask(task4));
    }
    
    @Test
    public void testReleaseTask() throws Exception {
        // Accept a task
        Task task = createTask("task-1", 15);
        assertTrue("Task should be accepted", coprocessorNode.acceptTask(task));
        assertEquals("Free slots after accepting task", 25, coprocessorNode.getFreeSlots());
        
        // Release the task
        coprocessorNode.releaseTask("task-1");
        
        assertEquals("Free slots should be restored", 40, coprocessorNode.getFreeSlots());
        assertEquals("Used slots should be zero", 0, coprocessorNode.getUsedSlots());
        assertEquals("Running task count should be zero", 0, coprocessorNode.getRunningTaskCount());
        
        // Verify capacity updates were reported (once for accept, once for release)
        verify(mockSdsClient, times(2)).updateCapacity(any(ClientCapacityMetrics.class));
    }
    
    @Test
    public void testReleaseUnknownTask() throws Exception {
        // Attempt to release a task that was never accepted
        coprocessorNode.releaseTask("unknown-task");
        
        // State should remain unchanged
        assertEquals("Free slots should remain unchanged", 40, coprocessorNode.getFreeSlots());
        assertEquals("Used slots should remain zero", 0, coprocessorNode.getUsedSlots());
        assertEquals("Running task count should remain zero", 0, coprocessorNode.getRunningTaskCount());
        
        // No capacity update should be reported
        verify(mockSdsClient, never()).updateCapacity(any());
    }
    
    @Test
    public void testAcceptTaskWithInvalidSlots() throws Exception {
        // Test with zero slots
        Task task1 = createTask("task-1", 0);
        assertFalse("Task with zero slots should be rejected", coprocessorNode.acceptTask(task1));
        
        // Test with negative slots
        Task task2 = createTask("task-2", -5);
        assertFalse("Task with negative slots should be rejected", coprocessorNode.acceptTask(task2));
        
        // State should remain unchanged
        assertEquals("Free slots should remain unchanged", 40, coprocessorNode.getFreeSlots());
        verify(mockSdsClient, never()).updateCapacity(any());
    }
    
    @Test
    public void testAcceptTaskWhenStopped() throws Exception {
        // Stop the coprocessor node
        coprocessorNode.stop();
        
        Task task = createTask("task-1", 10);
        boolean accepted = coprocessorNode.acceptTask(task);
        
        assertFalse("Task should be rejected when node is stopped", accepted);
        assertFalse("Node should not be running", coprocessorNode.isRunning());
        verify(mockSdsClient, never()).updateCapacity(any());
    }
    
    @Test
    public void testHasCapacityFor() throws Exception {
        assertTrue("Should have capacity for 40 slots", coprocessorNode.hasCapacityFor(40));
        assertTrue("Should have capacity for 20 slots", coprocessorNode.hasCapacityFor(20));
        assertFalse("Should not have capacity for 41 slots", coprocessorNode.hasCapacityFor(41));
        
        // Accept a task and test again
        Task task = createTask("task-1", 15);
        coprocessorNode.acceptTask(task);
        
        assertTrue("Should have capacity for 25 slots", coprocessorNode.hasCapacityFor(25));
        assertFalse("Should not have capacity for 26 slots", coprocessorNode.hasCapacityFor(26));
    }
    
    @Test
    public void testConcurrentTaskAcceptance() throws Exception {
        // This test verifies thread safety of slot allocation
        final int numThreads = 10;
        final int slotsPerTask = 4; // 10 * 4 = 40 slots total
        Thread[] threads = new Thread[numThreads];
        boolean[] results = new boolean[numThreads];
        
        // Create threads that try to accept tasks concurrently
        for (int i = 0; i < numThreads; i++) {
            final int taskIndex = i;
            threads[i] = new Thread(() -> {
                Task task = createTask("task-" + taskIndex, slotsPerTask);
                results[taskIndex] = coprocessorNode.acceptTask(task);
            });
        }
        
        // Start all threads
        for (Thread thread : threads) {
            thread.start();
        }
        
        // Wait for all threads to complete
        for (Thread thread : threads) {
            thread.join();
        }
        
        // Count successful acceptances
        int acceptedCount = 0;
        for (boolean result : results) {
            if (result) acceptedCount++;
        }
        
        assertEquals("Exactly 10 tasks should be accepted", 10, acceptedCount);
        assertEquals("All slots should be used", 0, coprocessorNode.getFreeSlots());
        assertEquals("Should have 10 running tasks", 10, coprocessorNode.getRunningTaskCount());
    }
    
    @Test
    public void testCapacityReportingFailure() throws Exception {
        // Configure mock to throw exception on capacity update
        doThrow(new RuntimeException("SDS unavailable")).when(mockSdsClient).updateCapacity(any());
        
        Task task = createTask("task-1", 10);
        
        // Task should still be accepted even if capacity reporting fails
        boolean accepted = coprocessorNode.acceptTask(task);
        assertTrue("Task should be accepted despite reporting failure", accepted);
        assertEquals("Slots should still be allocated", 30, coprocessorNode.getFreeSlots());
    }
    
    private Task createTask(String taskId, int requiredSlots) {
        return new Task(taskId, requiredSlots, Duration.ofSeconds(5));
    }
}