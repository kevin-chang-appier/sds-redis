package com.sds.backend.repository;

import com.sds.backend.config.TestRedisConfig;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.CapacityMetrics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for RedisNodeRepository using embedded Redis
 */
@SpringBootTest
@Import(TestRedisConfig.class)
@TestPropertySource(properties = {
    "sds.redis.host=localhost",
    "sds.redis.port=6370"
})
class RedisNodeRepositoryTest {
    
    @Autowired
    private RedisNodeRepository nodeRepository;
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    private Node testNode;
    private CapacityMetrics testCapacity;
    
    @BeforeEach
    void setUp() {
        // Clean up Redis before each test
        redisTemplate.getConnectionFactory().getConnection().flushAll();
        
        // Create test data
        testCapacity = new CapacityMetrics();
        testCapacity.setFreeSlots(30);
        testCapacity.setTotalSlots(40);
        testCapacity.setCpuUsage(0.65);
        testCapacity.setMemoryUsage(0.45);
        testCapacity.setLastUpdated(LocalDateTime.now());
        
        testNode = new Node();
        testNode.setNodeId("test-node-123");
        testNode.setHostname("test-host");
        testNode.setIpAddress("192.168.1.100");
        testNode.setServiceType("coprocessor");
        testNode.setStatus(NodeStatus.ACTIVE);
        testNode.setCapacityMetrics(testCapacity);
        testNode.setRegisteredAt(LocalDateTime.now());
    }
    
    @Test
    void testSaveAndFindById() {
        // Save node
        nodeRepository.save(testNode);
        
        // Find by ID
        Optional<Node> found = nodeRepository.findById("test-node-123");
        assertTrue(found.isPresent());
        
        Node foundNode = found.get();
        assertEquals("test-node-123", foundNode.getNodeId());
        assertEquals("test-host", foundNode.getHostname());
        assertEquals("coprocessor", foundNode.getServiceType());
        assertEquals(NodeStatus.ACTIVE, foundNode.getStatus());
    }
    
    @Test
    void testFindByIdNotFound() {
        Optional<Node> found = nodeRepository.findById("non-existent");
        assertFalse(found.isPresent());
    }
    
    @Test
    void testFindByServiceType() {
        // Save multiple nodes
        nodeRepository.save(testNode);
        
        Node webNode = new Node();
        webNode.setNodeId("web-node-456");
        webNode.setHostname("web-host");
        webNode.setIpAddress("192.168.1.101");
        webNode.setServiceType("web-service");
        webNode.setStatus(NodeStatus.ACTIVE);
        webNode.setRegisteredAt(LocalDateTime.now());
        nodeRepository.save(webNode);
        
        Node anotherCoprocessor = new Node();
        anotherCoprocessor.setNodeId("coprocessor-789");
        anotherCoprocessor.setHostname("coprocessor-host");
        anotherCoprocessor.setIpAddress("192.168.1.102");
        anotherCoprocessor.setServiceType("coprocessor");
        anotherCoprocessor.setStatus(NodeStatus.ACTIVE);
        anotherCoprocessor.setRegisteredAt(LocalDateTime.now());
        nodeRepository.save(anotherCoprocessor);
        
        // Find by service type
        List<Node> coprocessors = nodeRepository.findByServiceType("coprocessor");
        assertEquals(2, coprocessors.size());
        
        List<Node> webServices = nodeRepository.findByServiceType("web-service");
        assertEquals(1, webServices.size());
        assertEquals("web-node-456", webServices.get(0).getNodeId());
    }
    
    @Test
    void testFindActiveByServiceType() {
        // Save active node
        nodeRepository.save(testNode);
        
        // Save inactive node
        Node inactiveNode = new Node();
        inactiveNode.setNodeId("inactive-node");
        inactiveNode.setHostname("inactive-host");
        inactiveNode.setIpAddress("192.168.1.103");
        inactiveNode.setServiceType("coprocessor");
        inactiveNode.setStatus(NodeStatus.INACTIVE);
        inactiveNode.setRegisteredAt(LocalDateTime.now());
        nodeRepository.save(inactiveNode);
        
        // Save maintenance node
        Node maintenanceNode = new Node();
        maintenanceNode.setNodeId("maintenance-node");
        maintenanceNode.setHostname("maintenance-host");
        maintenanceNode.setIpAddress("192.168.1.104");
        maintenanceNode.setServiceType("coprocessor");
        maintenanceNode.setStatus(NodeStatus.ACTIVE);
        maintenanceNode.setRegisteredAt(LocalDateTime.now());
        nodeRepository.save(maintenanceNode);
        nodeRepository.setMaintenanceMode("maintenance-node", true);
        
        // Find active nodes only
        List<Node> activeNodes = nodeRepository.findActiveByServiceType("coprocessor");
        assertEquals(1, activeNodes.size());
        assertEquals("test-node-123", activeNodes.get(0).getNodeId());
    }
    
    @Test
    void testDeleteById() {
        // Save node
        nodeRepository.save(testNode);
        assertTrue(nodeRepository.existsById("test-node-123"));
        
        // Delete node
        nodeRepository.deleteById("test-node-123");
        assertFalse(nodeRepository.existsById("test-node-123"));
        
        // Verify it's not found
        Optional<Node> found = nodeRepository.findById("test-node-123");
        assertFalse(found.isPresent());
    }
    
    @Test
    void testUpdateCapacity() {
        // Save node
        nodeRepository.save(testNode);
        
        // Update capacity
        CapacityMetrics newCapacity = new CapacityMetrics();
        newCapacity.setFreeSlots(20);
        newCapacity.setTotalSlots(40);
        newCapacity.setCpuUsage(0.80);
        newCapacity.setMemoryUsage(0.60);
        newCapacity.setLastUpdated(LocalDateTime.now());
        
        nodeRepository.updateCapacity("test-node-123", newCapacity);
        
        // Verify update
        Optional<Node> found = nodeRepository.findById("test-node-123");
        assertTrue(found.isPresent());
        
        CapacityMetrics updatedCapacity = found.get().getCapacityMetrics();
        assertEquals(20, updatedCapacity.getFreeSlots());
        assertEquals(0.80, updatedCapacity.getCpuUsage(), 0.01);
    }
    
    @Test
    void testUpdateHeartbeat() {
        // Save inactive node
        testNode.setStatus(NodeStatus.INACTIVE);
        nodeRepository.save(testNode);
        
        // Update heartbeat
        nodeRepository.updateHeartbeat("test-node-123");
        
        // Verify node is now active
        Optional<Node> found = nodeRepository.findById("test-node-123");
        assertTrue(found.isPresent());
        assertEquals(NodeStatus.ACTIVE, found.get().getStatus());
    }
    
    @Test
    void testMaintenanceMode() {
        // Save node
        nodeRepository.save(testNode);
        
        // Initially not in maintenance
        assertFalse(nodeRepository.isInMaintenanceMode("test-node-123"));
        
        // Set maintenance mode
        nodeRepository.setMaintenanceMode("test-node-123", true);
        assertTrue(nodeRepository.isInMaintenanceMode("test-node-123"));
        
        // Verify node status is updated
        Optional<Node> found = nodeRepository.findById("test-node-123");
        assertTrue(found.isPresent());
        assertEquals(NodeStatus.MAINTENANCE, found.get().getStatus());
        
        // Remove maintenance mode
        nodeRepository.setMaintenanceMode("test-node-123", false);
        assertFalse(nodeRepository.isInMaintenanceMode("test-node-123"));
        
        // Verify node status is back to active
        found = nodeRepository.findById("test-node-123");
        assertTrue(found.isPresent());
        assertEquals(NodeStatus.ACTIVE, found.get().getStatus());
    }
    
    @Test
    void testFindInactiveNodes() throws InterruptedException {
        // Save node
        nodeRepository.save(testNode);
        
        // Update heartbeat
        nodeRepository.updateHeartbeat("test-node-123");
        
        // Initially no inactive nodes
        List<Node> inactiveNodes = nodeRepository.findInactiveNodes(1000); // 1 second timeout
        assertEquals(0, inactiveNodes.size());
        
        // Wait for heartbeat to timeout (simulate by not updating heartbeat)
        Thread.sleep(1100); // Wait longer than timeout
        
        // Now should find inactive node
        inactiveNodes = nodeRepository.findInactiveNodes(1000);
        assertEquals(1, inactiveNodes.size());
        assertEquals("test-node-123", inactiveNodes.get(0).getNodeId());
        assertEquals(NodeStatus.INACTIVE, inactiveNodes.get(0).getStatus());
    }
    
    @Test
    void testFindAll() {
        // Save multiple nodes of different service types
        nodeRepository.save(testNode);
        
        Node webNode = new Node();
        webNode.setNodeId("web-node-456");
        webNode.setHostname("web-host");
        webNode.setIpAddress("192.168.1.101");
        webNode.setServiceType("web-service");
        webNode.setStatus(NodeStatus.ACTIVE);
        webNode.setRegisteredAt(LocalDateTime.now());
        nodeRepository.save(webNode);
        
        // Find all nodes
        List<Node> allNodes = nodeRepository.findAll();
        assertEquals(2, allNodes.size());
        
        // Verify both nodes are present
        boolean foundTestNode = false;
        boolean foundWebNode = false;
        for (Node node : allNodes) {
            if ("test-node-123".equals(node.getNodeId())) {
                foundTestNode = true;
            } else if ("web-node-456".equals(node.getNodeId())) {
                foundWebNode = true;
            }
        }
        assertTrue(foundTestNode);
        assertTrue(foundWebNode);
    }
}