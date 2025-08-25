package com.sds.backend.service;

import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.model.Node;
import com.sds.backend.repository.NodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Service for processing capacity metric updates from nodes
 */
@Service
public class CapacityReporter {
    private static final Logger logger = LoggerFactory.getLogger(CapacityReporter.class);

    private final NodeRepository nodeRepository;

    @Autowired
    public CapacityReporter(NodeRepository nodeRepository) {
        this.nodeRepository = nodeRepository;
    }

    /**
     * Updates capacity metrics for a specific node
     * 
     * @param nodeId The unique identifier of the node
     * @param metrics The new capacity metrics
     * @return true if update was successful, false otherwise
     */
    public boolean updateCapacity(String nodeId, CapacityMetrics metrics) {
        try {
            // Validate metrics before processing
            metrics.validate();
            
            // Retrieve existing node
            Optional<Node> existingNode = nodeRepository.findById(nodeId);
            if (existingNode.isEmpty()) {
                logger.warn("Attempted to update capacity for non-existent node: {}", nodeId);
                return false;
            }

            Node node = existingNode.get();
            
            // Update the node's capacity metrics
            node.setCapacityMetrics(metrics);
            
            // Save updated node
            nodeRepository.save(node);
            
            logger.debug("Updated capacity metrics for node {}: free={}/{}, cpu={}, memory={}", 
                nodeId, metrics.getFreeSlots(), metrics.getTotalSlots(), 
                metrics.getCpuUsage(), metrics.getMemoryUsage());
            
            return true;
            
        } catch (IllegalArgumentException e) {
            logger.error("Invalid capacity metrics for node {}: {}", nodeId, e.getMessage());
            return false;
        } catch (Exception e) {
            logger.error("Failed to update capacity metrics for node {}: {}", nodeId, e.getMessage());
            return false;
        }
    }

    /**
     * Updates only slot information for a node (used during task execution)
     * 
     * @param nodeId The unique identifier of the node
     * @param freeSlots The new number of free slots
     * @return true if update was successful, false otherwise
     */
    public boolean updateSlots(String nodeId, int freeSlots) {
        try {
            Optional<Node> existingNode = nodeRepository.findById(nodeId);
            if (existingNode.isEmpty()) {
                logger.warn("Attempted to update slots for non-existent node: {}", nodeId);
                return false;
            }

            Node node = existingNode.get();
            CapacityMetrics metrics = node.getCapacityMetrics();
            
            if (metrics == null) {
                logger.warn("Node {} has no capacity metrics to update", nodeId);
                return false;
            }

            // Update only free slots
            metrics.setFreeSlots(freeSlots);
            
            // Save updated node
            nodeRepository.save(node);
            
            logger.debug("Updated slot count for node {}: free={}/{}", 
                nodeId, freeSlots, metrics.getTotalSlots());
            
            return true;
            
        } catch (IllegalArgumentException e) {
            logger.error("Invalid slot count for node {}: {}", nodeId, e.getMessage());
            return false;
        } catch (Exception e) {
            logger.error("Failed to update slot count for node {}: {}", nodeId, e.getMessage());
            return false;
        }
    }

    /**
     * Updates system resource metrics (CPU and memory) for a node
     * 
     * @param nodeId The unique identifier of the node
     * @param cpuUsage CPU usage as a percentage (0.0 to 1.0)
     * @param memoryUsage Memory usage as a percentage (0.0 to 1.0)
     * @return true if update was successful, false otherwise
     */
    public boolean updateSystemMetrics(String nodeId, double cpuUsage, double memoryUsage) {
        try {
            Optional<Node> existingNode = nodeRepository.findById(nodeId);
            if (existingNode.isEmpty()) {
                logger.warn("Attempted to update system metrics for non-existent node: {}", nodeId);
                return false;
            }

            Node node = existingNode.get();
            CapacityMetrics metrics = node.getCapacityMetrics();
            
            if (metrics == null) {
                logger.warn("Node {} has no capacity metrics to update", nodeId);
                return false;
            }

            // Update system metrics
            metrics.setCpuUsage(cpuUsage);
            metrics.setMemoryUsage(memoryUsage);
            
            // Save updated node
            nodeRepository.save(node);
            
            logger.debug("Updated system metrics for node {}: cpu={}, memory={}", 
                nodeId, cpuUsage, memoryUsage);
            
            return true;
            
        } catch (IllegalArgumentException e) {
            logger.error("Invalid system metrics for node {}: {}", nodeId, e.getMessage());
            return false;
        } catch (Exception e) {
            logger.error("Failed to update system metrics for node {}: {}", nodeId, e.getMessage());
            return false;
        }
    }

    /**
     * Retrieves current capacity metrics for a node
     * 
     * @param nodeId The unique identifier of the node
     * @return Optional containing the capacity metrics, or empty if node not found
     */
    public Optional<CapacityMetrics> getCapacityMetrics(String nodeId) {
        try {
            Optional<Node> node = nodeRepository.findById(nodeId);
            return node.map(Node::getCapacityMetrics);
        } catch (Exception e) {
            logger.error("Failed to retrieve capacity metrics for node {}: {}", nodeId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Checks if a node has sufficient capacity for a task requiring specific slots
     * 
     * @param nodeId The unique identifier of the node
     * @param requiredSlots Number of slots required
     * @return true if node has sufficient capacity, false otherwise
     */
    public boolean hasCapacity(String nodeId, int requiredSlots) {
        if (requiredSlots < 0) {
            return false;
        }
        
        Optional<CapacityMetrics> metrics = getCapacityMetrics(nodeId);
        return metrics.map(m -> m.getFreeSlots() >= requiredSlots).orElse(false);
    }
}