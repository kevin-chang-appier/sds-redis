package com.sds.coprocessor;

import com.sds.client.ServiceDiscoveryClient;
import com.sds.client.config.SDSConfig;
import com.sds.client.exception.SDSException;
import com.sds.coprocessor.config.CoprocessorConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.concurrent.CountDownLatch;

/**
 * Main application class for the coprocessor simulation
 * Integrates CoprocessorNode with ServiceDiscoveryClient
 * Implements requirements 6.3, 6.4, 7.1, 7.3
 */
public class CoprocessorApplication {
    
    private static final Logger logger = LoggerFactory.getLogger(CoprocessorApplication.class);
    
    private final CoprocessorConfig config;
    private final ServiceDiscoveryClient sdsClient;
    private final CoprocessorNode coprocessorNode;
    private final TaskExecutor taskExecutor;
    private volatile boolean running = false;
    
    public CoprocessorApplication(CoprocessorConfig config) {
        this.config = config;
        
        // Configure SDS client with coprocessor-specific metadata
        SDSConfig sdsConfig = config.getSdsConfig();
        sdsConfig.withMetadata("node_type", "coprocessor")
                .withMetadata("max_task_slots", String.valueOf(config.getMaxTaskSlots()))
                .withMetadata("min_task_slots", String.valueOf(config.getMinTaskSlots()))
                .withMetadata("task_duration_range", 
                             config.getMinTaskDurationSeconds() + "-" + config.getMaxTaskDurationSeconds() + "s");
        
        this.sdsClient = new ServiceDiscoveryClient(sdsConfig);
        this.coprocessorNode = new CoprocessorNode(config, sdsClient);
        this.taskExecutor = new TaskExecutor(config, coprocessorNode);
        
        logger.info("CoprocessorApplication initialized with {} total slots", config.getTotalSlots());
    }
    
    /**
     * Starts the coprocessor application
     * - Registers with SDS
     * - Starts heartbeat reporting
     * - Starts capacity reporting
     * - Begins task execution simulation
     */
    public void start() throws SDSException {
        if (running) {
            logger.warn("CoprocessorApplication is already running");
            return;
        }
        
        logger.info("Starting CoprocessorApplication...");
        
        try {
            // Start SDS client (registers node and begins heartbeat)
            sdsClient.start();
            logger.info("Connected to SDS and registered coprocessor node");
            
            // Start coprocessor node
            coprocessorNode.start();
            logger.info("CoprocessorNode started with {} free slots", coprocessorNode.getFreeSlots());
            
            // Start task executor
            taskExecutor.start();
            logger.info("TaskExecutor started with auto-generation: {}", config.isAutoGenerateTasks());
            
            running = true;
            logger.info("CoprocessorApplication started successfully");
            
        } catch (Exception e) {
            logger.error("Failed to start CoprocessorApplication", e);
            // Cleanup on failure
            stop();
            throw new SDSException("Failed to start coprocessor application", e);
        }
    }
    
    /**
     * Stops the coprocessor application gracefully
     * - Stops task generation and waits for running tasks to complete
     * - Deregisters from SDS
     * - Shuts down all components
     */
    public void stop() {
        if (!running) {
            return;
        }
        
        logger.info("Stopping CoprocessorApplication...");
        running = false;
        
        try {
            // Stop task executor first (stops accepting new tasks)
            taskExecutor.stop();
            logger.info("TaskExecutor stopped");
            
            // Stop coprocessor node (waits for running tasks to complete)
            coprocessorNode.stop();
            logger.info("CoprocessorNode stopped");
            
            // Stop SDS client (deregisters node)
            sdsClient.stop();
            logger.info("Disconnected from SDS");
            
            logger.info("CoprocessorApplication stopped successfully");
            
        } catch (Exception e) {
            logger.error("Error during CoprocessorApplication shutdown", e);
        }
    }
    
    /**
     * Runs the coprocessor application until interrupted
     */
    public void run() throws SDSException, InterruptedException {
        start();
        
        // Setup shutdown hook for graceful shutdown
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            logger.info("Shutdown signal received, stopping CoprocessorApplication...");
            stop();
        }));
        
        // Wait for shutdown signal
        CountDownLatch shutdownLatch = new CountDownLatch(1);
        
        // Keep the application running
        logger.info("CoprocessorApplication is running. Press Ctrl+C to stop.");
        
        try {
            shutdownLatch.await();
        } catch (InterruptedException e) {
            logger.info("Application interrupted");
            Thread.currentThread().interrupt();
        }
    }
    
    // Getters for monitoring and testing
    
    public boolean isRunning() {
        return running;
    }
    
    public CoprocessorNode getCoprocessorNode() {
        return coprocessorNode;
    }
    
    public TaskExecutor getTaskExecutor() {
        return taskExecutor;
    }
    
    public ServiceDiscoveryClient getSdsClient() {
        return sdsClient;
    }
    
    /**
     * Main method for running the coprocessor simulation
     */
    public static void main(String[] args) {
        try {
            // Parse configuration from environment variables or use defaults
            CoprocessorConfig config = createConfigFromEnvironment();
            
            CoprocessorApplication app = new CoprocessorApplication(config);
            app.run();
            
        } catch (Exception e) {
            logger.error("Failed to run CoprocessorApplication", e);
            System.exit(1);
        }
    }
    
    /**
     * Creates configuration from environment variables with sensible defaults
     */
    private static CoprocessorConfig createConfigFromEnvironment() {
        // Get total slots from environment or default to 40
        int totalSlots = getEnvInt("TOTAL_SLOTS", 40);
        
        CoprocessorConfig config = new CoprocessorConfig(totalSlots);
        
        // Configure task parameters
        config.setMinTaskSlots(getEnvInt("MIN_TASK_SLOTS", 1));
        config.setMaxTaskSlots(getEnvInt("MAX_TASK_SLOTS", 20));
        config.setMinTaskDurationSeconds(getEnvInt("MIN_TASK_DURATION_SECONDS", 2));
        config.setMaxTaskDurationSeconds(getEnvInt("MAX_TASK_DURATION_SECONDS", 10));
        config.setTaskGenerationIntervalSeconds(getEnvInt("TASK_GENERATION_INTERVAL_SECONDS", 5));
        config.setAutoGenerateTasks(getEnvBoolean("AUTO_GENERATE_TASKS", true));
        
        // Configure SDS connection
        String sdsUrl = System.getenv("SDS_URL");
        if (sdsUrl != null) {
            config.getSdsConfig().setSdsEndpoints(Arrays.asList(sdsUrl));
        }
        
        // Configure node metadata
        String nodeId = System.getenv("NODE_ID");
        if (nodeId != null) {
            config.getSdsConfig().withMetadata("node_id", nodeId);
        }
        
        String hostname = System.getenv("HOSTNAME");
        if (hostname != null) {
            config.getSdsConfig().withMetadata("hostname", hostname);
        }
        
        // Validate configuration
        config.validate();
        
        logger.info("Configuration loaded: totalSlots={}, taskSlots={}-{}, taskDuration={}s-{}s, autoGenerate={}", 
                   config.getTotalSlots(), 
                   config.getMinTaskSlots(), 
                   config.getMaxTaskSlots(),
                   config.getMinTaskDurationSeconds(), 
                   config.getMaxTaskDurationSeconds(),
                   config.isAutoGenerateTasks());
        
        return config;
    }
    
    private static int getEnvInt(String name, int defaultValue) {
        String value = System.getenv(name);
        if (value != null) {
            try {
                return Integer.parseInt(value);
            } catch (NumberFormatException e) {
                logger.warn("Invalid integer value for {}: {}, using default: {}", name, value, defaultValue);
            }
        }
        return defaultValue;
    }
    
    private static boolean getEnvBoolean(String name, boolean defaultValue) {
        String value = System.getenv(name);
        if (value != null) {
            return Boolean.parseBoolean(value);
        }
        return defaultValue;
    }
}