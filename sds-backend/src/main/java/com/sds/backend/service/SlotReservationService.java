package com.sds.backend.service;

import com.sds.backend.model.Node;
import com.sds.backend.repository.NodeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Service for atomic slot reservation and management
 */
@Service
public class SlotReservationService {
    private static final Logger logger = LoggerFactory.getLogger(SlotReservationService.class);

    @Autowired
    private NodeRepository nodeRepository;

    // Per-node locks for atomic operations
    private final ConcurrentHashMap<String, ReentrantLock> nodeLocks = new ConcurrentHashMap<>();

    /**
     * Atomically reserve slots on a node for a task assignment
     * Returns true if reservation was successful, false otherwise
     */
    public boolean reserveSlots(String nodeId, int requiredSlots, String assignmentId) {
        ReentrantLock lock = nodeLocks.computeIfAbsent(nodeId, k -> new ReentrantLock());
        
        lock.lock();
        try {
            // Get current node state
            Node node = nodeRepository.findById(nodeId).orElse(null);
            if (node == null) {
                logger.warn("Cannot reserve slots on non-existent node: {}", nodeId);
                return false;
            }

            // Check if node has sufficient capacity
            if (node.getCapacityMetrics() == null) {
                logger.warn("Node {} has no capacity metrics", nodeId);
                return false;
            }

            int currentFreeSlots = node.getCapacityMetrics().getFreeSlots();
            if (currentFreeSlots < requiredSlots) {
                logger.warn("Insufficient slots on node {}: required={}, available={}", 
                           nodeId, requiredSlots, currentFreeSlots);
                return false;
            }

            // Reserve the slots by updating capacity
            int newFreeSlots = currentFreeSlots - requiredSlots;
            node.getCapacityMetrics().setFreeSlots(newFreeSlots);
            
            // Update the node in repository
            nodeRepository.save(node);
            
            logger.info("Reserved {} slots on node {} for assignment {}", 
                       requiredSlots, nodeId, assignmentId);
            return true;

        } catch (Exception e) {
            logger.error("Error reserving slots on node {}: {}", nodeId, e.getMessage(), e);
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Release reserved slots back to the node (rollback operation)
     */
    public boolean releaseSlots(String nodeId, int slotsToRelease, String assignmentId) {
        ReentrantLock lock = nodeLocks.computeIfAbsent(nodeId, k -> new ReentrantLock());
        
        lock.lock();
        try {
            // Get current node state
            Node node = nodeRepository.findById(nodeId).orElse(null);
            if (node == null) {
                logger.warn("Cannot release slots on non-existent node: {}", nodeId);
                return false;
            }

            if (node.getCapacityMetrics() == null) {
                logger.warn("Node {} has no capacity metrics", nodeId);
                return false;
            }

            // Release the slots by updating capacity
            int currentFreeSlots = node.getCapacityMetrics().getFreeSlots();
            int totalSlots = node.getCapacityMetrics().getTotalSlots();
            int newFreeSlots = Math.min(currentFreeSlots + slotsToRelease, totalSlots);
            
            node.getCapacityMetrics().setFreeSlots(newFreeSlots);
            
            // Update the node in repository
            nodeRepository.save(node);
            
            logger.info("Released {} slots on node {} for assignment {}", 
                       slotsToRelease, nodeId, assignmentId);
            return true;

        } catch (Exception e) {
            logger.error("Error releasing slots on node {}: {}", nodeId, e.getMessage(), e);
            return false;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Check if a node has sufficient free slots (non-blocking check)
     */
    public boolean hasAvailableSlots(String nodeId, int requiredSlots) {
        try {
            Node node = nodeRepository.findById(nodeId).orElse(null);
            if (node == null || node.getCapacityMetrics() == null) {
                return false;
            }

            return node.getCapacityMetrics().getFreeSlots() >= requiredSlots;
        } catch (Exception e) {
            logger.error("Error checking available slots on node {}: {}", nodeId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * Get current free slots for a node
     */
    public int getCurrentFreeSlots(String nodeId) {
        try {
            Node node = nodeRepository.findById(nodeId).orElse(null);
            if (node == null || node.getCapacityMetrics() == null) {
                return 0;
            }

            return node.getCapacityMetrics().getFreeSlots();
        } catch (Exception e) {
            logger.error("Error getting free slots for node {}: {}", nodeId, e.getMessage(), e);
            return 0;
        }
    }
}