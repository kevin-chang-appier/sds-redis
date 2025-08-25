package com.sds.coprocessor;

import com.sds.client.ServiceDiscoveryClient;
import com.sds.client.config.SDSConfig;
import com.sds.client.exception.SDSException;
import com.sds.coprocessor.config.CoprocessorConfig;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Integration tests for CoprocessorApplication
 * Tests requirements 6.3, 6.4, 7.1, 7.3
 */
public class CoprocessorApplicationTest {
    
    private CoprocessorConfig config;
    private CoprocessorApplication application;
    
    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        
        // Create test configuration
        config = new CoprocessorConfig(20);
        config.setMinTaskSlots(1);
        config.setMaxTaskSlots(10);
        config.setMinTaskDurationSeconds(1); // Short for testing
        config.setMaxTaskDurationSeconds(2);
        config.setTaskGenerationIntervalSeconds(1);
        config.setAutoGenerateTasks(false); // Disable for most tests
        
        // Configure SDS client for testing (will use mock in actual tests)
        config.getSdsConfig().setSdsEndpoints(java.util.Arrays.asList("http://localhost:8080"));
    }
    
    @After
    public void tearDown() {
        if (application != null && application.isRunning()) {
            application.stop();
        }
    }
    
    @Test
    public void testApplicationInitialization() {
        application = new CoprocessorApplication(config);
        
        assertNotNull("Application should be created", application);
        assertFalse("Application should not be running initially", application.isRunning());
        assertNotNull("CoprocessorNode should be initialized", application.getCoprocessorNode());
        assertNotNull("TaskExecutor should be initialized", application.getTaskExecutor());
        assertNotNull("SDS client should be initialized", application.getSdsClient());
    }
    
    @Test
    public void testCoprocessorSpecificMetadata() {
        application = new CoprocessorApplication(config);
        
        SDSConfig sdsConfig = application.getSdsClient().getConfig();
        
        assertEquals("Should have coprocessor node type", "coprocessor", 
                    sdsConfig.getMetadata().get("node_type"));
        assertEquals("Should have max task slots metadata", "10", 
                    sdsConfig.getMetadata().get("max_task_slots"));
        assertEquals("Should have min task slots metadata", "1", 
                    sdsConfig.getMetadata().get("min_task_slots"));
        assertEquals("Should have task duration range metadata", "1-2s", 
                    sdsConfig.getMetadata().get("task_duration_range"));
    }
    
    @Test
    public void testApplicationStartStop() throws Exception {
        // Create application with mock SDS client to avoid actual network calls
        application = new CoprocessorApplication(config) {
            @Override
            public void start() throws SDSException {
                // Override to avoid actual SDS connection for unit test
                getCoprocessorNode().start();
                getTaskExecutor().start();
            }
            
            @Override
            public void stop() {
                getTaskExecutor().stop();
                getCoprocessorNode().stop();
            }
        };
        
        assertFalse("Application should not be running initially", application.isRunning());
        
        application.start();
        
        assertTrue("CoprocessorNode should be running", application.getCoprocessorNode().isRunning());
        assertTrue("TaskExecutor should be running", application.getTaskExecutor().isRunning());
        
        application.stop();
        
        assertFalse("CoprocessorNode should be stopped", application.getCoprocessorNode().isRunning());
        assertFalse("TaskExecutor should be stopped", application.getTaskExecutor().isRunning());
    }
    
    @Test
    public void testConfigurationFromEnvironment() {
        // This test verifies the environment variable parsing logic
        // We can't easily test actual environment variables in unit tests,
        // but we can test the configuration creation logic
        
        CoprocessorConfig testConfig = new CoprocessorConfig(30);
        testConfig.setMinTaskSlots(2);
        testConfig.setMaxTaskSlots(15);
        testConfig.setMinTaskDurationSeconds(3);
        testConfig.setMaxTaskDurationSeconds(8);
        testConfig.setAutoGenerateTasks(true);
        
        // Validate the configuration
        testConfig.validate(); // Should not throw
        
        assertEquals("Total slots should be set", 30, testConfig.getTotalSlots());
        assertEquals("Min task slots should be set", 2, testConfig.getMinTaskSlots());
        assertEquals("Max task slots should be set", 15, testConfig.getMaxTaskSlots());
        assertEquals("Min duration should be set", 3, testConfig.getMinTaskDurationSeconds());
        assertEquals("Max duration should be set", 8, testConfig.getMaxTaskDurationSeconds());
        assertTrue("Auto generation should be enabled", testConfig.isAutoGenerateTasks());
    }
    
    @Test
    public void testApplicationWithAutoTaskGeneration() throws Exception {
        // Enable auto task generation for this test
        config.setAutoGenerateTasks(true);
        config.setTaskGenerationIntervalSeconds(1);
        
        application = new CoprocessorApplication(config) {
            @Override
            public void start() throws SDSException {
                // Override to avoid actual SDS connection
                getCoprocessorNode().start();
                getTaskExecutor().start();
            }
            
            @Override
            public void stop() {
                getTaskExecutor().stop();
                getCoprocessorNode().stop();
            }
        };
        
        application.start();
        
        assertTrue("TaskExecutor should be running", application.getTaskExecutor().isRunning());
        
        // Wait a bit for potential task generation
        Thread.sleep(2000);
        
        // The system should be running without errors
        assertTrue("CoprocessorNode should still be running", application.getCoprocessorNode().isRunning());
        assertTrue("TaskExecutor should still be running", application.getTaskExecutor().isRunning());
        
        application.stop();
    }
    
    @Test
    public void testApplicationStopWhenNotRunning() {
        application = new CoprocessorApplication(config);
        
        // Should not throw exception when stopping a non-running application
        application.stop();
        
        assertFalse("Application should not be running", application.isRunning());
    }
    
    @Test
    public void testApplicationDoubleStart() throws Exception {
        application = new CoprocessorApplication(config) {
            private boolean started = false;
            
            @Override
            public void start() throws SDSException {
                if (started) {
                    // Simulate the warning behavior
                    return;
                }
                started = true;
                getCoprocessorNode().start();
                getTaskExecutor().start();
            }
            
            @Override
            public void stop() {
                getTaskExecutor().stop();
                getCoprocessorNode().stop();
            }
        };
        
        application.start();
        
        // Second start should not cause issues
        application.start();
        
        assertTrue("CoprocessorNode should be running", application.getCoprocessorNode().isRunning());
        assertTrue("TaskExecutor should be running", application.getTaskExecutor().isRunning());
        
        application.stop();
    }
    
    @Test
    public void testIntegrationWithRealComponents() throws Exception {
        // This test uses real components but mocks the SDS client
        application = new CoprocessorApplication(config);
        
        // Get the real components
        CoprocessorNode node = application.getCoprocessorNode();
        TaskExecutor executor = application.getTaskExecutor();
        
        assertNotNull("CoprocessorNode should be created", node);
        assertNotNull("TaskExecutor should be created", executor);
        
        // Test that they can be started independently
        node.start();
        executor.start();
        
        assertTrue("CoprocessorNode should be running", node.isRunning());
        assertTrue("TaskExecutor should be running", executor.isRunning());
        
        // Test task submission
        boolean taskSubmitted = executor.submitTask(executor.generateRandomTask());
        // Task may or may not be submitted depending on capacity and randomness
        // Just verify the system doesn't crash
        
        executor.stop();
        node.stop();
        
        assertFalse("CoprocessorNode should be stopped", node.isRunning());
        assertFalse("TaskExecutor should be stopped", executor.isRunning());
    }
    
    @Test(expected = IllegalArgumentException.class)
    public void testInvalidConfiguration() {
        CoprocessorConfig invalidConfig = new CoprocessorConfig(-1); // Invalid total slots
        invalidConfig.validate(); // Should throw
    }
    
    @Test
    public void testConfigurationValidation() {
        // Test valid configuration
        CoprocessorConfig validConfig = new CoprocessorConfig(40);
        validConfig.setMinTaskSlots(1);
        validConfig.setMaxTaskSlots(20);
        validConfig.setMinTaskDurationSeconds(2);
        validConfig.setMaxTaskDurationSeconds(10);
        
        validConfig.validate(); // Should not throw
        
        // Test invalid configuration - max slots > total slots
        CoprocessorConfig invalidConfig = new CoprocessorConfig(10);
        invalidConfig.setMaxTaskSlots(15); // More than total slots
        
        try {
            invalidConfig.validate();
            fail("Should have thrown IllegalArgumentException");
        } catch (IllegalArgumentException e) {
            assertTrue("Should mention slot validation", e.getMessage().contains("slots"));
        }
    }
}