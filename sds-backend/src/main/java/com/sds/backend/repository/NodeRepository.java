package com.sds.backend.repository;

import com.sds.backend.model.Node;
import com.sds.backend.model.CapacityMetrics;
import java.util.List;
import java.util.Optional;

/**
 * Repository interface for Node CRUD operations
 */
public interface NodeRepository {
    
    /**
     * Save or update a node in Redis
     */
    Node save(Node node);
    
    /**
     * Find a node by its ID
     */
    Optional<Node> findById(String nodeId);
    
    /**
     * Find all nodes of a specific service type
     */
    List<Node> findByServiceType(String serviceType);
    
    /**
     * Find all active nodes of a specific service type
     */
    List<Node> findActiveByServiceType(String serviceType);
    
    /**
     * Find all nodes (across all service types)
     */
    List<Node> findAll();
    
    /**
     * Delete a node by its ID
     */
    boolean deleteById(String nodeId);
    
    /**
     * Check if a node exists
     */
    boolean existsById(String nodeId);
    
    /**
     * Update node's capacity metrics
     */
    void updateCapacity(String nodeId, CapacityMetrics capacityMetrics);
    
    /**
     * Update node's heartbeat timestamp
     */
    void updateHeartbeat(String nodeId);
    
    /**
     * Set maintenance mode for a node
     */
    void setMaintenanceMode(String nodeId, boolean maintenanceMode);
    
    /**
     * Check if node is in maintenance mode
     */
    boolean isInMaintenanceMode(String nodeId);
    
    /**
     * Get nodes that haven't sent heartbeat within timeout period
     */
    List<Node> findInactiveNodes(long timeoutMillis);
    
    /**
     * Find a node by hostname and service type (for duplicate detection)
     */
    Optional<Node> findByHostnameAndServiceType(String hostname, String serviceType);
}