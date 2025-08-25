package com.sds.backend.service;

import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.repository.NodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Service responsible for processing heartbeats and detecting node liveness
 * Runs background tasks to detect inactive nodes and update their status
 */
@Service
public class HeartbeatProcessor {
    
    private static final Logger logger = LoggerFactory.getLogger(HeartbeatProcessor.class);
    
    // 30-second timeout as per requirements
    private static final long HEARTBEAT_TIMEOUT_MILLIS = 30_000;
    
    // 5-minute cleanup timeout for inactive nodes
    private static final long CLEANUP_TIMEOUT_MILLIS = 5 * 60 * 1000;
    
    @Autowired
    private NodeRepository nodeRepository;
    
    private final AtomicBoolean running = new AtomicBoolean(false);
    
    @PostConstruct
    public void start() {
        running.set(true);
        logger.info("HeartbeatProcessor started - monitoring node liveness with {}ms timeout", 
                   HEARTBEAT_TIMEOUT_MILLIS);
    }
    
    @PreDestroy
    public void stop() {
        running.set(false);
        logger.info("HeartbeatProcessor stopped");
    }
    
    /**
     * Process a heartbeat from a node, optionally updating capacity metrics
     * @param nodeId The node identifier
     * @param capacityMetrics Optional capacity metrics to update
     * @return true if heartbeat was successfully processed
     */
    public boolean processHeartbeat(String nodeId, CapacityMetrics capacityMetrics) {
        if (!StringUtils.hasText(nodeId)) {
            logger.warn("Attempted to process heartbeat with null or empty nodeId");
            return false;
        }
        
        try {
            // Update heartbeat timestamp
            nodeRepository.updateHeartbeat(nodeId);
            
            // Update capacity metrics if provided
            if (capacityMetrics != null) {
                nodeRepository.updateCapacity(nodeId, capacityMetrics);
            }
            
            logger.debug("Processed heartbeat for node: {}", nodeId);
            return true;
            
        } catch (Exception e) {
            logger.error("Failed to process heartbeat for node {}: {}", nodeId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Check if a node is currently active (has sent heartbeat within timeout)
     * @param nodeId The node identifier to check
     * @return true if node is active
     */
    public boolean isNodeActive(String nodeId) {
        if (!StringUtils.hasText(nodeId)) {
            return false;
        }
        
        try {
            Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
            if (nodeOpt.isPresent()) {
                Node node = nodeOpt.get();
                return NodeStatus.ACTIVE.equals(node.getStatus()) && 
                       !nodeRepository.isInMaintenanceMode(nodeId);
            }
            return false;
        } catch (Exception e) {
            logger.error("Failed to check node activity for {}: {}", nodeId, e.getMessage());
            return false;
        }
    }
    
    /**
     * Scheduled task to detect and mark inactive nodes
     * Runs every 10 seconds to check for heartbeat timeouts
     */
    @Scheduled(fixedDelay = 10_000) // Run every 10 seconds
    public void detectInactiveNodes() {
        if (!running.get()) {
            return;
        }
        
        try {
            List<Node> inactiveNodes = nodeRepository.findInactiveNodes(HEARTBEAT_TIMEOUT_MILLIS);
            
            if (!inactiveNodes.isEmpty()) {
                logger.info("Detected {} inactive nodes due to heartbeat timeout", inactiveNodes.size());
                
                for (Node node : inactiveNodes) {
                    logger.warn("Node {} ({}) marked as inactive - no heartbeat for {}ms", 
                               node.getNodeId(), node.getHostname(), HEARTBEAT_TIMEOUT_MILLIS);
                }
            }
            
        } catch (Exception e) {
            logger.error("Error during inactive node detection: {}", e.getMessage());
        }
    }
    
    /**
     * Scheduled task to clean up nodes that have been inactive for extended period
     * Runs every 2 minutes to remove nodes inactive for more than 5 minutes
     */
    @Scheduled(fixedDelay = 120_000) // Run every 2 minutes
    public void cleanupInactiveNodes() {
        if (!running.get()) {
            return;
        }
        
        try {
            List<Node> allNodes = nodeRepository.findAll();
            int cleanedUp = 0;
            
            for (Node node : allNodes) {
                if (NodeStatus.INACTIVE.equals(node.getStatus())) {
                    // Check if node has been inactive for more than cleanup timeout
                    if (shouldCleanupNode(node)) {
                        nodeRepository.deleteById(node.getNodeId());
                        cleanedUp++;
                        logger.info("Cleaned up inactive node {} ({}) - inactive for more than {}ms", 
                                   node.getNodeId(), node.getHostname(), CLEANUP_TIMEOUT_MILLIS);
                    }
                }
            }
            
            if (cleanedUp > 0) {
                logger.info("Cleaned up {} inactive nodes", cleanedUp);
            }
            
        } catch (Exception e) {
            logger.error("Error during inactive node cleanup: {}", e.getMessage());
        }
    }
    
    /**
     * Check if an inactive node should be cleaned up
     * @param node The node to check
     * @return true if node should be removed
     */
    private boolean shouldCleanupNode(Node node) {
        if (node.getLastHeartbeat() == null) {
            return true; // No heartbeat recorded, safe to cleanup
        }
        
        // Convert LocalDateTime to millis for comparison
        long lastHeartbeatMillis = java.sql.Timestamp.valueOf(node.getLastHeartbeat()).getTime();
        long currentMillis = System.currentTimeMillis();
        
        return (currentMillis - lastHeartbeatMillis) > CLEANUP_TIMEOUT_MILLIS;
    }
    
    /**
     * Get current heartbeat timeout in milliseconds
     * @return heartbeat timeout value
     */
    public long getHeartbeatTimeoutMillis() {
        return HEARTBEAT_TIMEOUT_MILLIS;
    }
    
    /**
     * Get current cleanup timeout in milliseconds
     * @return cleanup timeout value
     */
    public long getCleanupTimeoutMillis() {
        return CLEANUP_TIMEOUT_MILLIS;
    }
    
    /**
     * Check if the heartbeat processor is currently running
     * @return true if processor is active
     */
    public boolean isRunning() {
        return running.get();
    }
    
    /**
     * Get statistics about node status
     * @return NodeStatusStats containing counts of nodes by status
     */
    public NodeStatusStats getNodeStatusStats() {
        try {
            List<Node> allNodes = nodeRepository.findAll();
            
            int activeCount = 0;
            int inactiveCount = 0;
            int maintenanceCount = 0;
            
            for (Node node : allNodes) {
                switch (node.getStatus()) {
                    case ACTIVE:
                        if (nodeRepository.isInMaintenanceMode(node.getNodeId())) {
                            maintenanceCount++;
                        } else {
                            activeCount++;
                        }
                        break;
                    case INACTIVE:
                        inactiveCount++;
                        break;
                    case MAINTENANCE:
                        maintenanceCount++;
                        break;
                }
            }
            
            return new NodeStatusStats(activeCount, inactiveCount, maintenanceCount);
            
        } catch (Exception e) {
            logger.error("Failed to get node status statistics: {}", e.getMessage());
            return new NodeStatusStats(0, 0, 0);
        }
    }
    
    /**
     * Statistics class for node status counts
     */
    public static class NodeStatusStats {
        private final int activeCount;
        private final int inactiveCount;
        private final int maintenanceCount;
        
        public NodeStatusStats(int activeCount, int inactiveCount, int maintenanceCount) {
            this.activeCount = activeCount;
            this.inactiveCount = inactiveCount;
            this.maintenanceCount = maintenanceCount;
        }
        
        public int getActiveCount() { return activeCount; }
        public int getInactiveCount() { return inactiveCount; }
        public int getMaintenanceCount() { return maintenanceCount; }
        public int getTotalCount() { return activeCount + inactiveCount + maintenanceCount; }
        
        @Override
        public String toString() {
            return String.format("NodeStatusStats{active=%d, inactive=%d, maintenance=%d, total=%d}", 
                               activeCount, inactiveCount, maintenanceCount, getTotalCount());
        }
    }
}