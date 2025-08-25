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

public class HeartbeatManagerTest {
    
    @Mock
    private SDSHttpClient httpClient;
    
    @Mock
    private Supplier<String> nodeIdSupplier;
    
    @Mock
    private Supplier<ClientCapacityMetrics> capacitySupplier;
    
    private SDSConfig config;
    private HeartbeatManager heartbeatManager;
    private ClientCapacityMetrics testCapacity;
    
    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        
        config = new SDSConfig("test-service");
        config.setHeartbeatIntervalSeconds(1); // Fast for testing
        config.setMaxRetries(2);
        config.setRetryDelayMs(10); // Fast for testing
        
        testCapacity = new ClientCapacityMetrics(5, 10, 0.5, 0.3);
        
        when(nodeIdSupplier.get()).thenReturn("test-node-123");
        when(capacitySupplier.get()).thenReturn(testCapacity);
        
        heartbeatManager = new HeartbeatManager(config, httpClient, nodeIdSupplier, capacitySupplier);
    }
    
    @After
    public void tearDown() {
        if (heartbeatManager != null) {
            heartbeatManager.shutdown();
        }
    }
    
    @Test
    public void testInitialState() {
        assertFalse("Should not be running initially", heartbeatManager.isRunning());
        assertEquals("Should have zero consecutive failures", 0, heartbeatManager.getConsecutiveFailures());
    }
    
    @Test
    public void testStartStopHeartbeat() throws InterruptedException {
        // Test start
        heartbeatManager.startHeartbeat();
        assertTrue("Should be running after start", heartbeatManager.isRunning());
        
        // Wait for at least one heartbeat
        Thread.sleep(1500);
        
        // Test stop
        heartbeatManager.stopHeartbeat();
        assertFalse("Should not be running after stop", heartbeatManager.isRunning());
        assertEquals("Consecutive failures should be reset", 0, heartbeatManager.getConsecutiveFailures());
    }
    
    @Test
    public void testStartWhenAlreadyRunning() {
        heartbeatManager.startHeartbeat();
        assertTrue("Should be running", heartbeatManager.isRunning());
        
        // Start again - should not cause issues
        heartbeatManager.startHeartbeat();
        assertTrue("Should still be running", heartbeatManager.isRunning());
    }
    
    @Test
    public void testStopWhenNotRunning() {
        assertFalse("Should not be running initially", heartbeatManager.isRunning());
        
        // Stop when not running - should not cause issues
        heartbeatManager.stopHeartbeat();
        assertFalse("Should still not be running", heartbeatManager.isRunning());
    }
    
    @Test
    public void testSuccessfulHeartbeat() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        
        // Mock successful HTTP call
        doAnswer(invocation -> {
            latch.countDown();
            return null;
        }).when(httpClient).put(eq("/api/nodes/test-node-123/heartbeat"), any(), eq(Void.class));
        
        heartbeatManager.startHeartbeat();
        
        // Wait for heartbeat to be sent
        assertTrue("Heartbeat should be sent", latch.await(2, TimeUnit.SECONDS));
        
        // Verify the request
        verify(httpClient, atLeastOnce()).put(eq("/api/nodes/test-node-123/heartbeat"), 
            argThat(request -> {
                HeartbeatManager.HeartbeatRequest req = (HeartbeatManager.HeartbeatRequest) request;
                return req.getFreeSlots() == 5 && req.getTotalSlots() == 10 &&
                       req.getCpuUsage() == 0.5 && req.getMemoryUsage() == 0.3;
            }), eq(Void.class));
        
        assertEquals("Should have no consecutive failures", 0, heartbeatManager.getConsecutiveFailures());
    }
    
    @Test
    public void testHeartbeatWithoutNodeId() throws Exception {
        when(nodeIdSupplier.get()).thenReturn(null);
        
        heartbeatManager.startHeartbeat();
        Thread.sleep(1500);
        
        // Should not make HTTP call when node ID is null
        verify(httpClient, never()).put(anyString(), any(), any());
    }
    
    @Test
    public void testHeartbeatWithoutCapacity() throws Exception {
        when(capacitySupplier.get()).thenReturn(null);
        
        heartbeatManager.startHeartbeat();
        Thread.sleep(1500);
        
        // Should not make HTTP call when capacity is null
        verify(httpClient, never()).put(anyString(), any(), any());
    }
    
    @Test
    public void testHeartbeatFailureAndRetry() throws Exception {
        CountDownLatch latch = new CountDownLatch(3); // Expect 3 attempts (1 + 2 retries)
        
        // Mock failing HTTP calls
        doAnswer(invocation -> {
            latch.countDown();
            throw new SDSException("Connection failed");
        }).when(httpClient).put(anyString(), any(), eq(Void.class));
        
        heartbeatManager.startHeartbeat();
        
        // Wait for retries to complete
        assertTrue("Should attempt retries", latch.await(5, TimeUnit.SECONDS));
        
        // Give a bit more time for the failure count to be updated
        Thread.sleep(100);
        
        // Should have consecutive failures
        assertTrue("Should have consecutive failures", heartbeatManager.getConsecutiveFailures() > 0);
    }
    
    @Test
    public void testHeartbeatRecoveryAfterFailure() throws Exception {
        CountDownLatch failureLatch = new CountDownLatch(1);
        CountDownLatch successLatch = new CountDownLatch(1);
        
        // First call fails, second succeeds
        doAnswer(invocation -> {
            if (failureLatch.getCount() > 0) {
                failureLatch.countDown();
                throw new SDSException("Connection failed");
            } else {
                successLatch.countDown();
                return null;
            }
        }).when(httpClient).put(anyString(), any(), eq(Void.class));
        
        heartbeatManager.startHeartbeat();
        
        // Wait for failure and then success
        assertTrue("Should fail first", failureLatch.await(2, TimeUnit.SECONDS));
        assertTrue("Should succeed after", successLatch.await(3, TimeUnit.SECONDS));
        
        // Eventually should recover (consecutive failures reset to 0)
        Thread.sleep(500); // Give time for failure count to reset
        assertEquals("Should reset consecutive failures on success", 0, heartbeatManager.getConsecutiveFailures());
    }
    
    @Test
    public void testShutdown() throws InterruptedException {
        heartbeatManager.startHeartbeat();
        assertTrue("Should be running", heartbeatManager.isRunning());
        
        heartbeatManager.shutdown();
        assertFalse("Should not be running after shutdown", heartbeatManager.isRunning());
        
        // After shutdown, the scheduler is terminated, so we can't test starting again
        // This is expected behavior - once shutdown, the manager should not be reusable
    }
    
    @Test
    public void testHeartbeatRequestDTO() {
        ClientCapacityMetrics capacity = new ClientCapacityMetrics(8, 20, 0.75, 0.60);
        HeartbeatManager.HeartbeatRequest request = new HeartbeatManager.HeartbeatRequest(capacity);
        
        assertEquals("Free slots should match", 8, request.getFreeSlots());
        assertEquals("Total slots should match", 20, request.getTotalSlots());
        assertEquals("CPU usage should match", 0.75, request.getCpuUsage(), 0.001);
        assertEquals("Memory usage should match", 0.60, request.getMemoryUsage(), 0.001);
    }
    
    @Test
    public void testHeartbeatRequestDTOSetters() {
        HeartbeatManager.HeartbeatRequest request = new HeartbeatManager.HeartbeatRequest();
        
        request.setFreeSlots(15);
        request.setTotalSlots(30);
        request.setCpuUsage(0.85);
        request.setMemoryUsage(0.70);
        
        assertEquals("Free slots should be set", 15, request.getFreeSlots());
        assertEquals("Total slots should be set", 30, request.getTotalSlots());
        assertEquals("CPU usage should be set", 0.85, request.getCpuUsage(), 0.001);
        assertEquals("Memory usage should be set", 0.70, request.getMemoryUsage(), 0.001);
    }
}