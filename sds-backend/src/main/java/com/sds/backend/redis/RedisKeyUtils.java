package com.sds.backend.redis;

/**
 * Utility class for Redis key naming conventions
 * Provides consistent key generation for different data types
 */
public class RedisKeyUtils {
    
    // Key prefixes
    private static final String NODE_PREFIX = "nodes";
    private static final String SERVICE_PREFIX = "services";
    private static final String HEARTBEAT_PREFIX = "heartbeats";
    private static final String MAINTENANCE_PREFIX = "maintenance";
    
    // Key separators
    private static final String SEPARATOR = ":";
    
    /**
     * Generate key for storing node data
     * Format: "nodes:{service_type}:{node_id}"
     */
    public static String nodeKey(String serviceType, String nodeId) {
        return NODE_PREFIX + SEPARATOR + serviceType + SEPARATOR + nodeId;
    }
    
    /**
     * Generate key for service type index
     * Format: "services:{service_type}"
     */
    public static String serviceKey(String serviceType) {
        return SERVICE_PREFIX + SEPARATOR + serviceType;
    }
    
    /**
     * Generate key for heartbeat tracking
     * Format: "heartbeats:{node_id}"
     */
    public static String heartbeatKey(String nodeId) {
        return HEARTBEAT_PREFIX + SEPARATOR + nodeId;
    }
    
    /**
     * Generate key for maintenance mode tracking
     * Format: "maintenance:{node_id}"
     */
    public static String maintenanceKey(String nodeId) {
        return MAINTENANCE_PREFIX + SEPARATOR + nodeId;
    }
    
    /**
     * Generate pattern for scanning nodes by service type
     * Format: "nodes:{service_type}:*"
     */
    public static String nodePattern(String serviceType) {
        return NODE_PREFIX + SEPARATOR + serviceType + SEPARATOR + "*";
    }
    
    /**
     * Generate pattern for scanning all nodes
     * Format: "nodes:*"
     */
    public static String allNodesPattern() {
        return NODE_PREFIX + SEPARATOR + "*";
    }
    
    /**
     * Extract node ID from a node key
     * Input: "nodes:coprocessor:uuid-123"
     * Output: "uuid-123"
     */
    public static String extractNodeId(String nodeKey) {
        String[] parts = nodeKey.split(SEPARATOR);
        if (parts.length >= 3) {
            return parts[2];
        }
        throw new IllegalArgumentException("Invalid node key format: " + nodeKey);
    }
    
    /**
     * Extract service type from a node key
     * Input: "nodes:coprocessor:uuid-123"
     * Output: "coprocessor"
     */
    public static String extractServiceType(String nodeKey) {
        String[] parts = nodeKey.split(SEPARATOR);
        if (parts.length >= 2) {
            return parts[1];
        }
        throw new IllegalArgumentException("Invalid node key format: " + nodeKey);
    }
    
    /**
     * Validate if a key follows the node key format
     */
    public static boolean isValidNodeKey(String key) {
        if (key == null || key.isEmpty()) {
            return false;
        }
        String[] parts = key.split(SEPARATOR);
        return parts.length >= 3 && NODE_PREFIX.equals(parts[0]);
    }
}