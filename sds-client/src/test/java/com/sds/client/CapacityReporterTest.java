package com.sds.client;

import com.sds.client.config.SDSConfig;
import com.sds.client.exception.SDSException;
import com.sds.client.http.SDSHttpClient;
import com.sds.client.model.ClientCapacityMetrics;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.Assert.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

public class CapacityReporterTest {
    
    @Mock
    private SDSHttpClient httpClient;
    
    @Mock
    private Supplier<String> nodeIdSupplier;
    
    private SDSConfig config;
    private CapacityReporter capacityReporter;
    
    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        
        config = new SDSConfig("test-service");
        config.setCapacityReportingIntervalSeconds(1); // Fast for testing
        config.setMaxRetries(2);
        config.setRetryDelayMs(10); // Fast for testing
        
        when(nodeIdSupplier.get()).thenReturn("test-node-123");
        
        capacityReporter = new CapacityReporter(config, httpClient, nodeIdSupplier);
    }
    
    @After
    public void tearDown() {
        if (capacityReporter != null) {
            capacityReporter.shutdown();
        }
    }
    
    @Test
    public void testInitialState() {
        assertFalse("Should not be running initially", capacityReporter.isRunning());
        assertEquals("Should have zero pending updates", 0, capacityReporter.getPendingUpdateCount());
        assertNull("Should have no last reported metrics", capacityReporter.getLastReported());
    }
    
    @Test
    public void testStartStopReporting() throws InterruptedException {
        // Test start
        capacityReporter.startReporting();
        assertTrue("Should be running after start", capacityReporter.isRunning());
        
        // Wait a bit
        Thread.sleep(500);
        
        // Test stop
        capacityReporter.stopReporting();
        assertFalse("Should not be running after stop", capacityReporter.isRunning());
    }
    
    @Test
    public void testStartWhenAlreadyRunning() {
        capacityReporter.startReporting();
        assertTrue("Should be running", capacityReporter.isRunning());
        
        // Start again - should not cause issues
        capacityReporter.startReporting();
        assertTrue("Should still be running", capacityReporter.isRunning());
    }
    
    @Test
    public void testStopWhenNotRunning() {
        assertFalse("Should not be running initially", capacityReporter.isRunning());
        
        // Stop when not running - should not cause issues
        capacityReporter.stopReporting();
        assertFalse("Should still not be running", capacityReporter.isRunning());
    }
    
    @Test
    public void testReportCapacityQueuing() {
        ClientCapacityMetrics metrics1 = new ClientCapacityMetrics(5, 10, 0.5, 0.3);
        ClientCapacityMetrics metrics2 = new ClientCapacityMetrics(3, 10, 0.7, 0.4);
        
        capacityReporter.reportCapacity(metrics1);
        assertEquals("Should have one pending update", 1, capacityReporter.getPendingUpdateCount());
        
        capacityReporter.reportCapacity(metrics2);
        assertEquals("Should have two pending updates", 2, capacityReporter.getPendingUpdateCount());
    }
    
    @Test
    public void testReportCapacityWithNullMetrics() {
        capacityReporter.reportCapacity(null);
        assertEquals("Should not queue null metrics", 0, capacityReporter.getPendingUpdateCount());
    }
    
    @Test
    public void testReportCapacityAfterShutdown() {
        capacityReporter.shutdown();
        
        ClientCapacityMetrics metrics = new ClientCapacityMetrics(5, 10, 0.5, 0.3);
        capacityReporter.reportCapacity(metrics);
        
        assertEquals("Should not queue after shutdown", 0, capacityReporter.getPendingUpdateCount());
    }
    
    @Test
    public void testImmediateCapacityReporting() throws Exception {
        ClientCapacityMetrics metrics = new ClientCapacityMetrics(8, 20, 0.6, 0.4);
        
        capacityReporter.reportCapacityImmediate(metrics);
        
        // Verify the request
        verify(httpClient).put(eq("/api/nodes/test-node-123/capacity"), 
            argThat(request -> {
                CapacityReporter.CapacityUpdateRequest req = (CapacityReporter.CapacityUpdateRequest) request;
                return req.getFreeSlots() == 8 && req.getTotalSlots() == 20 &&
                       req.getCpuUsage() == 0.6 && req.getMemoryUsage() == 0.4;
            }), eq(Void.class));
        
        assertEquals("Should update last reported", metrics.getFreeSlots(), 
            capacityReporter.getLastReported().getFreeSlots());
    }
    
    @Test
    public void testImmediateCapacityReportingWithNullMetrics() {
        try {
            capacityReporter.reportCapacityImmediate(null);
            fail("Should throw IllegalArgumentException for null metrics");
        } catch (IllegalArgumentException e) {
            assertEquals("Capacity metrics cannot be null", e.getMessage());
        } catch (SDSException e) {
            fail("Should throw IllegalArgumentException, not SDSException");
        }
    }
    
    @Test
    public void testImmediateCapacityReportingWithoutNodeId() {
        when(nodeIdSupplier.get()).thenReturn(null);
        
        ClientCapacityMetrics metrics = new ClientCapacityMetrics(5, 10, 0.5, 0.3);
        
        try {
            capacityReporter.reportCapacityImmediate(metrics);
            fail("Should throw SDSException when node not registered");
        } catch (SDSException e) {
            assertEquals("Cannot report capacity - node not registered", e.getMessage());
        }
    }
    
    @Test
    public void testBatchedCapacityReporting() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        
        // Mock successful HTTP call
        doAnswer(invocation -> {
            latch.countDown();
            return null;
        }).when(httpClient).put(anyString(), any(), eq(Void.class));
        
        // Queue multiple updates
        capacityReporter.reportCapacity(new ClientCapacityMetrics(5, 10, 0.5, 0.3));
        capacityReporter.reportCapacity(new ClientCapacityMetrics(3, 10, 0.7, 0.4));
        capacityReporter.reportCapacity(new ClientCapacityMetrics(1, 10, 0.9, 0.5));
        
        capacityReporter.startReporting();
        
        // Wait for reporting to happen
        assertTrue("Capacity should be reported", latch.await(2, TimeUnit.SECONDS));
        
        // Should only make one HTTP call (batching - latest update only)
        verify(httpClient, times(1)).put(eq("/api/nodes/test-node-123/capacity"), 
            argThat(request -> {
                CapacityReporter.CapacityUpdateRequest req = (CapacityReporter.CapacityUpdateRequest) request;
                return req.getFreeSlots() == 1; // Latest update
            }), eq(Void.class));
        
        assertEquals("Should clear pending updates", 0, capacityReporter.getPendingUpdateCount());
    }
    
    @Test
    public void testCapacityReportingWithoutNodeId() throws Exception {
        when(nodeIdSupplier.get()).thenReturn(null);
        
        capacityReporter.reportCapacity(new ClientCapacityMetrics(5, 10, 0.5, 0.3));
        capacityReporter.startReporting();
        
        Thread.sleep(1500);
        
        // Should not make HTTP call when node ID is null
        verify(httpClient, never()).put(anyString(), any(), any());
        
        // Update should remain in queue
        assertEquals("Should keep update in queue", 1, capacityReporter.getPendingUpdateCount());
    }
    
    @Test
    public void testCapacityReportingFailureAndRetry() throws Exception {
        CountDownLatch latch = new CountDownLatch(3); // Expect 3 attempts (1 + 2 retries)
        
        // Mock failing HTTP calls
        doAnswer(invocation -> {
            latch.countDown();
            throw new SDSException("Connection failed");
        }).when(httpClient).put(anyString(), any(), eq(Void.class));
        
        capacityReporter.reportCapacity(new ClientCapacityMetrics(5, 10, 0.5, 0.3));
        capacityReporter.startReporting();
        
        // Wait for retries to complete
        assertTrue("Should attempt retries", latch.await(5, TimeUnit.SECONDS));
        
        // Give time for re-queuing to happen
        Thread.sleep(100);
        
        // Update should be re-queued for retry
        assertEquals("Should re-queue failed update", 1, capacityReporter.getPendingUpdateCount());
    }
    
    @Test
    public void testShutdown() throws InterruptedException {
        capacityReporter.startReporting();
        assertTrue("Should be running", capacityReporter.isRunning());
        
        capacityReporter.shutdown();
        assertFalse("Should not be running after shutdown", capacityReporter.isRunning());
        
        // Should not be able to start after shutdown
        capacityReporter.startReporting();
        assertFalse("Should not start after shutdown", capacityReporter.isRunning());
    }
    
    @Test
    public void testCapacityUpdateRequestDTO() {
        ClientCapacityMetrics capacity = new ClientCapacityMetrics(12, 25, 0.8, 0.65);
        CapacityReporter.CapacityUpdateRequest request = new CapacityReporter.CapacityUpdateRequest(capacity);
        
        assertEquals("Free slots should match", 12, request.getFreeSlots());
        assertEquals("Total slots should match", 25, request.getTotalSlots());
        assertEquals("CPU usage should match", 0.8, request.getCpuUsage(), 0.001);
        assertEquals("Memory usage should match", 0.65, request.getMemoryUsage(), 0.001);
    }
    
    @Test
    public void testCapacityUpdateRequestDTOSetters() {
        CapacityReporter.CapacityUpdateRequest request = new CapacityReporter.CapacityUpdateRequest();
        
        request.setFreeSlots(18);
        request.setTotalSlots(35);
        request.setCpuUsage(0.9);
        request.setMemoryUsage(0.75);
        
        assertEquals("Free slots should be set", 18, request.getFreeSlots());
        assertEquals("Total slots should be set", 35, request.getTotalSlots());
        assertEquals("CPU usage should be set", 0.9, request.getCpuUsage(), 0.001);
        assertEquals("Memory usage should be set", 0.75, request.getMemoryUsage(), 0.001);
    }
}