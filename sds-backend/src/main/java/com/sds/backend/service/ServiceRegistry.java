package com.sds.backend.service;

import com.sds.backend.model.Node;
import com.sds.backend.model.CapacityMetrics;
import java.util.List;
import java.util.Optional;

/**
 * Core interface for service registry operations
 */
public interface ServiceRegistry {
    
    /**
     * Register a new node in the service registry
     * @param node The node to register
     * @return The registered node with assigned ID
     */
    Node registerNode(Node node);
    
    /**
     * Update heartbeat for a node and optionally update capacity metrics
     * @param nodeId The node identifier
     * @param capacityMetrics Optional capacity metrics to update
     * @return true if heartbeat was successfully updated
     */
    boolean updateHeartbeat(String nodeId, CapacityMetrics capacityMetrics);
    
    /**
     * Deregister a node from the service registry
     * @param nodeId The node identifier to deregister
     * @return true if node was successfully deregistered
     */
    boolean deregisterNode(String nodeId);
    
    /**
     * Get all active nodes for a specific service type
     * @param serviceType The service type to filter by
     * @return List of active nodes for the service type
     */
    List<Node> getActiveNodes(String serviceType);
    
    /**
     * Get a specific node by its ID
     * @param nodeId The node identifier
     * @return Optional containing the node if found
     */
    Optional<Node> getNode(String nodeId);
    
    /**
     * Set maintenance mode for a node
     * @param nodeId The node identifier
     * @param maintenanceMode true to enable maintenance mode, false to disable
     * @return true if maintenance mode was successfully updated
     */
    boolean setMaintenanceMode(String nodeId, boolean maintenanceMode);
    
    /**
     * Get all nodes regardless of status
     * @return List of all registered nodes
     */
    List<Node> getAllNodes();
    
    /**
     * Clean up inactive nodes that haven't sent heartbeats
     * @param timeoutMinutes Number of minutes after which inactive nodes are removed
     * @return Number of nodes cleaned up
     */
    int cleanupInactiveNodes(int timeoutMinutes);
}