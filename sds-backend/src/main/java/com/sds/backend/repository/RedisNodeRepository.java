package com.sds.backend.repository;

import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.redis.RedisKeyUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Redis implementation of NodeRepository
 */
@Repository
public class RedisNodeRepository implements NodeRepository {
    
    private static final Logger logger = LoggerFactory.getLogger(RedisNodeRepository.class);
    private static final long HEARTBEAT_TTL_SECONDS = 35; // 5 seconds buffer beyond 30-second timeout
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    @Override
    public Node save(Node node) {
        String nodeKey = RedisKeyUtils.nodeKey(node.getServiceType(), node.getNodeId());
        String serviceKey = RedisKeyUtils.serviceKey(node.getServiceType());
        
        // Save node data
        redisTemplate.opsForValue().set(nodeKey, node);
        
        // Add to service type index
        redisTemplate.opsForSet().add(serviceKey, node.getNodeId());
        
        // Update heartbeat
        updateHeartbeat(node.getNodeId());
        
        return node;
    }
    
    @Override
    public Optional<Node> findById(String nodeId) {
        // Try common service types first for better performance
        String[] commonServiceTypes = {"coprocessor", "backend", "client", "worker"};
        
        for (String serviceType : commonServiceTypes) {
            String nodeKey = RedisKeyUtils.nodeKey(serviceType, nodeId);
            try {
                Object nodeData = redisTemplate.opsForValue().get(nodeKey);
                if (nodeData != null) {
                    if (nodeData instanceof Node) {
                        return Optional.of((Node) nodeData);
                    }
                    // Handle case where JSON deserialization might have issues
                    logger.debug("Found node data for key {} but it's not a Node instance: {}", nodeKey, nodeData.getClass());
                }
            } catch (Exception e) {
                logger.warn("Error retrieving node with key {}: {}", nodeKey, e.getMessage());
            }
        }
        
        // Fallback to scanning all keys if not found in common service types
        Set<String> keys = redisTemplate.keys(RedisKeyUtils.allNodesPattern());
        if (keys != null) {
            for (String key : keys) {
                if (key.endsWith(":" + nodeId)) {
                    try {
                        Object nodeData = redisTemplate.opsForValue().get(key);
                        if (nodeData != null) {
                            if (nodeData instanceof Node) {
                                return Optional.of((Node) nodeData);
                            }
                            logger.debug("Found node data for key {} but it's not a Node instance: {}", key, nodeData.getClass());
                        }
                    } catch (Exception e) {
                        logger.warn("Error retrieving node with key {}: {}", key, e.getMessage());
                    }
                }
            }
        }
        return Optional.empty();
    }
    
    @Override
    public List<Node> findByServiceType(String serviceType) {
        Set<Object> nodeIdsObj = redisTemplate.opsForSet().members(RedisKeyUtils.serviceKey(serviceType));
        Set<String> nodeIds = new HashSet<>();
        if (nodeIdsObj != null) {
            for (Object obj : nodeIdsObj) {
                if (obj instanceof String) {
                    nodeIds.add((String) obj);
                }
            }
        }
        if (nodeIds == null || nodeIds.isEmpty()) {
            return new ArrayList<>();
        }
        
        List<Node> nodes = new ArrayList<>();
        for (String nodeId : nodeIds) {
            String nodeKey = RedisKeyUtils.nodeKey(serviceType, nodeId);
            Object nodeData = redisTemplate.opsForValue().get(nodeKey);
            if (nodeData instanceof Node) {
                nodes.add((Node) nodeData);
            }
        }
        return nodes;
    }
    
    @Override
    public List<Node> findActiveByServiceType(String serviceType) {
        return findByServiceType(serviceType).stream()
                .filter(node -> NodeStatus.ACTIVE.equals(node.getStatus()))
                .filter(node -> !isInMaintenanceMode(node.getNodeId()))
                .collect(Collectors.toList());
    }
    
    @Override
    public List<Node> findAll() {
        Set<String> keys = redisTemplate.keys(RedisKeyUtils.allNodesPattern());
        if (keys == null || keys.isEmpty()) {
            return new ArrayList<>();
        }
        
        List<Node> nodes = new ArrayList<>();
        for (String key : keys) {
            if (RedisKeyUtils.isValidNodeKey(key)) {
                Object nodeData = redisTemplate.opsForValue().get(key);
                if (nodeData instanceof Node) {
                    nodes.add((Node) nodeData);
                }
            }
        }
        return nodes;
    }
    
    @Override
    public boolean deleteById(String nodeId) {
        Optional<Node> nodeOpt = findById(nodeId);
        if (nodeOpt.isPresent()) {
            Node node = nodeOpt.get();
            String nodeKey = RedisKeyUtils.nodeKey(node.getServiceType(), nodeId);
            String serviceKey = RedisKeyUtils.serviceKey(node.getServiceType());
            String heartbeatKey = RedisKeyUtils.heartbeatKey(nodeId);
            String maintenanceKey = RedisKeyUtils.maintenanceKey(nodeId);
            
            // Remove node data
            redisTemplate.delete(nodeKey);
            
            // Remove from service type index
            redisTemplate.opsForSet().remove(serviceKey, nodeId);
            
            // Remove heartbeat tracking
            redisTemplate.delete(heartbeatKey);
            
            // Remove maintenance mode tracking
            redisTemplate.delete(maintenanceKey);
            
            return true;
        }
        return false;
    }
    
    @Override
    public boolean existsById(String nodeId) {
        return findById(nodeId).isPresent();
    }
    
    @Override
    public void updateCapacity(String nodeId, CapacityMetrics capacityMetrics) {
        Optional<Node> nodeOpt = findById(nodeId);
        if (nodeOpt.isPresent()) {
            Node node = nodeOpt.get();
            node.setCapacityMetrics(capacityMetrics);
            save(node);
        }
    }
    
    @Override
    public void updateHeartbeat(String nodeId) {
        String heartbeatKey = RedisKeyUtils.heartbeatKey(nodeId);
        long timestamp = System.currentTimeMillis();
        
        // Set heartbeat timestamp with TTL
        redisTemplate.opsForValue().set(heartbeatKey, timestamp, HEARTBEAT_TTL_SECONDS, TimeUnit.SECONDS);
        
        // Update node status to active if it exists
        Optional<Node> nodeOpt = findById(nodeId);
        if (nodeOpt.isPresent()) {
            Node node = nodeOpt.get();
            if (NodeStatus.INACTIVE.equals(node.getStatus())) {
                node.setStatus(NodeStatus.ACTIVE);
                save(node);
            }
        }
    }
    
    @Override
    public void setMaintenanceMode(String nodeId, boolean maintenanceMode) {
        String maintenanceKey = RedisKeyUtils.maintenanceKey(nodeId);
        
        if (maintenanceMode) {
            redisTemplate.opsForValue().set(maintenanceKey, "true");
        } else {
            redisTemplate.delete(maintenanceKey);
        }
        
        // Update node status
        Optional<Node> nodeOpt = findById(nodeId);
        if (nodeOpt.isPresent()) {
            Node node = nodeOpt.get();
            node.setStatus(maintenanceMode ? NodeStatus.MAINTENANCE : NodeStatus.ACTIVE);
            save(node);
        }
    }
    
    @Override
    public boolean isInMaintenanceMode(String nodeId) {
        String maintenanceKey = RedisKeyUtils.maintenanceKey(nodeId);
        return Boolean.TRUE.equals(redisTemplate.hasKey(maintenanceKey));
    }
    
    @Override
    public List<Node> findInactiveNodes(long timeoutMillis) {
        List<Node> allNodes = findAll();
        List<Node> inactiveNodes = new ArrayList<>();
        long currentTime = System.currentTimeMillis();
        
        for (Node node : allNodes) {
            if (NodeStatus.ACTIVE.equals(node.getStatus())) {
                String heartbeatKey = RedisKeyUtils.heartbeatKey(node.getNodeId());
                Object timestampObj = redisTemplate.opsForValue().get(heartbeatKey);
                
                if (timestampObj == null) {
                    // No heartbeat found, mark as inactive
                    node.setStatus(NodeStatus.INACTIVE);
                    save(node);
                    inactiveNodes.add(node);
                } else if (timestampObj instanceof Long) {
                    long lastHeartbeat = (Long) timestampObj;
                    if (currentTime - lastHeartbeat > timeoutMillis) {
                        // Heartbeat timeout, mark as inactive
                        node.setStatus(NodeStatus.INACTIVE);
                        save(node);
                        inactiveNodes.add(node);
                    }
                }
            }
        }
        
        return inactiveNodes;
    }
    
    @Override
    public Optional<Node> findByHostnameAndServiceType(String hostname, String serviceType) {
        List<Node> nodes = findByServiceType(serviceType);
        return nodes.stream()
                .filter(node -> hostname.equals(node.getHostname()))
                .findFirst();
    }

    /**
     * Updates only the slot information for a node
     */
    public void updateSlots(String nodeId, int freeSlots) {
        Optional<Node> nodeOpt = findById(nodeId);
        if (nodeOpt.isPresent()) {
            Node node = nodeOpt.get();
            CapacityMetrics metrics = node.getCapacityMetrics();
            if (metrics != null) {
                metrics.setFreeSlots(freeSlots);
                save(node);
            }
        }
    }

    /**
     * Updates system resource metrics (CPU and memory) for a node
     */
    public void updateSystemMetrics(String nodeId, double cpuUsage, double memoryUsage) {
        Optional<Node> nodeOpt = findById(nodeId);
        if (nodeOpt.isPresent()) {
            Node node = nodeOpt.get();
            CapacityMetrics metrics = node.getCapacityMetrics();
            if (metrics != null) {
                metrics.setCpuUsage(cpuUsage);
                metrics.setMemoryUsage(memoryUsage);
                save(node);
            }
        }
    }

    /**
     * Finds nodes with available capacity for a given number of slots
     */
    public List<Node> findNodesWithCapacity(String serviceType, int requiredSlots) {
        return findActiveByServiceType(serviceType).stream()
                .filter(node -> {
                    CapacityMetrics metrics = node.getCapacityMetrics();
                    return metrics != null && metrics.getFreeSlots() >= requiredSlots;
                })
                .collect(Collectors.toList());
    }

    /**
     * Gets capacity metrics for a specific node
     */
    public Optional<CapacityMetrics> getCapacityMetrics(String nodeId) {
        Optional<Node> nodeOpt = findById(nodeId);
        return nodeOpt.map(Node::getCapacityMetrics);
    }
}