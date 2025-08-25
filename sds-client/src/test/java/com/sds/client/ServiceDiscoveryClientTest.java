package com.sds.client;

import com.sds.client.config.SDSConfig;
import com.sds.client.exception.RegistrationException;
import com.sds.client.exception.SDSException;
import com.sds.client.model.ClientCapacityMetrics;
import com.sds.client.model.ServiceNode;
import org.junit.Before;
import org.junit.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ServiceDiscoveryClientTest {
    
    private SDSConfig config;
    private ServiceDiscoveryClient client;
    
    @Before
    public void setUp() {
        config = new SDSConfig("test-service")
            .withTotalSlots(10)
            .withFreeSlots(8)
            .withMetadata("version", "1.0.0");
        
        client = new ServiceDiscoveryClient(config);
    }
    
    @Test
    public void testConstructorValidation() {
        // Test null config
        try {
            new ServiceDiscoveryClient(null);
            fail("Should throw IllegalArgumentException for null config");
        } catch (IllegalArgumentException e) {
            assertEquals("SDSConfig cannot be null", e.getMessage());
        }
        
        // Test null service type
        SDSConfig invalidConfig = new SDSConfig();
        try {
            new ServiceDiscoveryClient(invalidConfig);
            fail("Should throw IllegalArgumentException for null service type");
        } catch (IllegalArgumentException e) {
            assertEquals("Service type must be specified in config", e.getMessage());
        }
        
        // Test empty service type
        invalidConfig.setServiceType("");
        try {
            new ServiceDiscoveryClient(invalidConfig);
            fail("Should throw IllegalArgumentException for empty service type");
        } catch (IllegalArgumentException e) {
            assertEquals("Service type must be specified in config", e.getMessage());
        }
    }
    
    @Test
    public void testInitialState() {
        assertFalse("Client should not be started initially", client.isStarted());
        assertNull("Node ID should be null initially", client.getNodeId());
        assertNotNull("Current capacity should be initialized", client.getCurrentCapacity());
        assertEquals("Total slots should match config", 10, client.getCurrentCapacity().getTotalSlots());
        assertEquals("Free slots should match config", 8, client.getCurrentCapacity().getFreeSlots());
        assertSame("Config should be accessible", config, client.getConfig());
    }
    
    @Test
    public void testCapacityInitialization() {
        ClientCapacityMetrics capacity = client.getCurrentCapacity();
        assertNotNull("Capacity should be initialized", capacity);
        assertEquals("Total slots from metadata", 10, capacity.getTotalSlots());
        assertEquals("Free slots from metadata", 8, capacity.getFreeSlots());
        assertEquals("CPU usage from metadata", 0.0, capacity.getCpuUsage(), 0.001);
        assertEquals("Memory usage from metadata", 0.0, capacity.getMemoryUsage(), 0.001);
    }
    
    @Test
    public void testUpdateCapacity() {
        ClientCapacityMetrics newMetrics = new ClientCapacityMetrics(5, 10, 0.75, 0.60);
        
        client.updateCapacity(newMetrics);
        
        ClientCapacityMetrics current = client.getCurrentCapacity();
        assertEquals("Free slots should be updated", 5, current.getFreeSlots());
        assertEquals("Total slots should be updated", 10, current.getTotalSlots());
        assertEquals("CPU usage should be updated", 0.75, current.getCpuUsage(), 0.001);
        assertEquals("Memory usage should be updated", 0.60, current.getMemoryUsage(), 0.001);
    }
    
    @Test
    public void testUpdateCapacityValidation() {
        try {
            client.updateCapacity(null);
            fail("Should throw IllegalArgumentException for null metrics");
        } catch (IllegalArgumentException e) {
            assertEquals("Capacity metrics cannot be null", e.getMessage());
        }
    }
    
    @Test
    public void testDiscoverNodesValidation() throws SDSException {
        // Test null service type
        try {
            client.discoverNodes(null);
            fail("Should throw IllegalArgumentException for null service type");
        } catch (IllegalArgumentException e) {
            assertEquals("Service type cannot be null or empty", e.getMessage());
        }
        
        // Test empty service type
        try {
            client.discoverNodes("");
            fail("Should throw IllegalArgumentException for empty service type");
        } catch (IllegalArgumentException e) {
            assertEquals("Service type cannot be null or empty", e.getMessage());
        }
        
        // Test whitespace service type
        try {
            client.discoverNodes("   ");
            fail("Should throw IllegalArgumentException for whitespace service type");
        } catch (IllegalArgumentException e) {
            assertEquals("Service type cannot be null or empty", e.getMessage());
        }
    }
    
    @Test
    public void testStartStopLifecycle() throws SDSException {
        // Mock the HTTP client to avoid actual network calls
        ServiceDiscoveryClient spyClient = spy(client);
        doNothing().when(spyClient).registerNode();
        doNothing().when(spyClient).deregisterNode();
        
        // Test start
        assertFalse("Should not be started initially", spyClient.isStarted());
        spyClient.start();
        assertTrue("Should be started after start()", spyClient.isStarted());
        
        // Test start when already started
        spyClient.start(); // Should not throw exception
        assertTrue("Should remain started", spyClient.isStarted());
        
        // Test stop
        spyClient.stop();
        assertFalse("Should not be started after stop()", spyClient.isStarted());
        
        // Test stop when already stopped
        spyClient.stop(); // Should not throw exception
        assertFalse("Should remain stopped", spyClient.isStarted());
    }
    
    @Test
    public void testStartWithAutoRegisterDisabled() throws SDSException {
        config.setAutoRegister(false);
        ServiceDiscoveryClient spyClient = spy(new ServiceDiscoveryClient(config));
        
        spyClient.start();
        
        verify(spyClient, never()).registerNode();
        assertTrue("Should be started", spyClient.isStarted());
    }
    
    @Test
    public void testHeartbeatManagerIntegration() throws SDSException {
        ServiceDiscoveryClient spyClient = spy(client);
        doNothing().when(spyClient).registerNode();
        doNothing().when(spyClient).deregisterNode();
        
        // Test heartbeat manager is initialized
        assertNotNull("Heartbeat manager should be initialized", spyClient.getHeartbeatManager());
        assertFalse("Heartbeat should not be running initially", spyClient.getHeartbeatManager().isRunning());
        
        // Start client
        spyClient.start();
        assertTrue("Heartbeat should be running after start", spyClient.getHeartbeatManager().isRunning());
        
        // Stop client
        spyClient.stop();
        assertFalse("Heartbeat should not be running after stop", spyClient.getHeartbeatManager().isRunning());
    }
    
    @Test
    public void testStartWithAutoHeartbeatDisabled() throws SDSException {
        config.setAutoHeartbeat(false);
        ServiceDiscoveryClient spyClient = spy(new ServiceDiscoveryClient(config));
        doNothing().when(spyClient).registerNode();
        
        spyClient.start();
        
        assertFalse("Heartbeat should not be running when auto-heartbeat disabled", 
            spyClient.getHeartbeatManager().isRunning());
    }
    
    @Test
    public void testCapacityReporterIntegration() throws SDSException {
        ServiceDiscoveryClient spyClient = spy(client);
        doNothing().when(spyClient).registerNode();
        doNothing().when(spyClient).deregisterNode();
        
        // Test capacity reporter is initialized
        assertNotNull("Capacity reporter should be initialized", spyClient.getCapacityReporter());
        assertFalse("Capacity reporter should not be running initially", spyClient.getCapacityReporter().isRunning());
        
        // Start client
        spyClient.start();
        assertTrue("Capacity reporter should be running after start", spyClient.getCapacityReporter().isRunning());
        
        // Stop client
        spyClient.stop();
        assertFalse("Capacity reporter should not be running after stop", spyClient.getCapacityReporter().isRunning());
    }
    
    @Test
    public void testStartWithAutoCapacityReportingDisabled() throws SDSException {
        config.setAutoCapacityReporting(false);
        ServiceDiscoveryClient spyClient = spy(new ServiceDiscoveryClient(config));
        doNothing().when(spyClient).registerNode();
        
        spyClient.start();
        
        assertFalse("Capacity reporting should not be running when auto-capacity-reporting disabled", 
            spyClient.getCapacityReporter().isRunning());
    }
    
    @Test
    public void testUpdateCapacityTriggersReporting() {
        ClientCapacityMetrics newMetrics = new ClientCapacityMetrics(3, 10, 0.8, 0.7);
        
        client.updateCapacity(newMetrics);
        
        // Should queue the capacity update
        assertEquals("Should queue capacity update", 1, client.getCapacityReporter().getPendingUpdateCount());
    }
    
    @Test
    public void testReportCapacityImmediate() throws SDSException {
        ServiceDiscoveryClient spyClient = spy(client);
        
        // Mock the registration to set a node ID
        doAnswer(invocation -> {
            // Use reflection to set the nodeId since registerNode() is mocked
            java.lang.reflect.Field nodeIdField = ServiceDiscoveryClient.class.getDeclaredField("nodeId");
            nodeIdField.setAccessible(true);
            ((java.util.concurrent.atomic.AtomicReference<String>) nodeIdField.get(spyClient)).set("test-node-123");
            return null;
        }).when(spyClient).registerNode();
        
        // Set node ID by starting the client
        spyClient.start();
        
        try {
            spyClient.reportCapacityImmediate();
            fail("Should throw SDSException due to HTTP call failure");
        } catch (SDSException e) {
            // Expected in unit test without proper HTTP mocking
            assertTrue("Should fail due to HTTP call", e.getMessage().contains("HTTP") || 
                      e.getMessage().contains("Connection") || e.getMessage().contains("failed") ||
                      e.getMessage().contains("All retry attempts failed"));
        }
    }
    
    @Test
    public void testReportCapacityImmediateWithoutNodeId() throws SDSException {
        // Create client without starting it (no node ID)
        try {
            client.reportCapacityImmediate();
            fail("Should throw SDSException when node not registered");
        } catch (SDSException e) {
            assertEquals("Cannot report capacity - node not registered", e.getMessage());
        }
    }
    
    @Test
    public void testStartFailureRollback() throws SDSException {
        ServiceDiscoveryClient spyClient = spy(client);
        doThrow(new RegistrationException("Registration failed")).when(spyClient).registerNode();
        
        try {
            spyClient.start();
            fail("Should throw SDSException when registration fails");
        } catch (SDSException e) {
            assertEquals("Failed to start SDS client", e.getMessage());
            assertFalse("Should not be started after failure", spyClient.isStarted());
        }
    }
}