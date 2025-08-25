package com.sds.backend.repository;

import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.model.CapacityMetrics;
import com.sds.backend.redis.RedisKeyUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.ValueOperations;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for RedisNodeRepository using mocked RedisTemplate
 */
@ExtendWith(MockitoExtension.class)
class RedisNodeRepositoryUnitTest {
    
    @Mock
    private RedisTemplate<String, Object> redisTemplate;
    
    @Mock
    private ValueOperations<String, Object> valueOperations;
    
    @Mock
    private SetOperations<String, Object> setOperations;
    
    @InjectMocks
    private RedisNodeRepository nodeRepository;
    
    private Node testNode;
    private CapacityMetrics testCapacity;
    
    @BeforeEach
    void setUp() {
        // Setup mock operations
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(redisTemplate.opsForSet()).thenReturn(setOperations);
        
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
    void testSave() {
        // Execute save
        nodeRepository.save(testNode);
        
        // Verify Redis operations
        String expectedNodeKey = RedisKeyUtils.nodeKey("coprocessor", "test-node-123");
        String expectedServiceKey = RedisKeyUtils.serviceKey("coprocessor");
        String expectedHeartbeatKey = RedisKeyUtils.heartbeatKey("test-node-123");
        
        verify(valueOperations).set(expectedNodeKey, testNode);
        verify(setOperations).add(expectedServiceKey, "test-node-123");
        verify(valueOperations).set(eq(expectedHeartbeatKey), anyLong(), eq(35L), eq(TimeUnit.SECONDS));
    }
    
    @Test
    void testFindByIdFound() {
        // Setup mock to return node keys
        Set<String> mockKeys = new HashSet<>();
        mockKeys.add("nodes:coprocessor:test-node-123");
        when(redisTemplate.keys("nodes:*")).thenReturn(mockKeys);
        when(valueOperations.get("nodes:coprocessor:test-node-123")).thenReturn(testNode);
        
        // Execute find
        Optional<Node> result = nodeRepository.findById("test-node-123");
        
        // Verify result
        assertTrue(result.isPresent());
        assertEquals("test-node-123", result.get().getNodeId());
        assertEquals("coprocessor", result.get().getServiceType());
    }
    
    @Test
    void testFindByIdNotFound() {
        // Setup mock to return empty keys
        when(redisTemplate.keys("nodes:*")).thenReturn(new HashSet<>());
        
        // Execute find
        Optional<Node> result = nodeRepository.findById("non-existent");
        
        // Verify result
        assertFalse(result.isPresent());
    }
    
    @Test
    void testFindByServiceType() {
        // Setup mock data
        Set<Object> mockNodeIds = new HashSet<>();
        mockNodeIds.add("test-node-123");
        mockNodeIds.add("test-node-456");
        
        when(setOperations.members("services:coprocessor")).thenReturn(mockNodeIds);
        when(valueOperations.get("nodes:coprocessor:test-node-123")).thenReturn(testNode);
        
        Node secondNode = new Node();
        secondNode.setNodeId("test-node-456");
        secondNode.setServiceType("coprocessor");
        when(valueOperations.get("nodes:coprocessor:test-node-456")).thenReturn(secondNode);
        
        // Execute find
        List<Node> result = nodeRepository.findByServiceType("coprocessor");
        
        // Verify result
        assertEquals(2, result.size());
        assertTrue(result.stream().anyMatch(n -> "test-node-123".equals(n.getNodeId())));
        assertTrue(result.stream().anyMatch(n -> "test-node-456".equals(n.getNodeId())));
    }
    
    @Test
    void testUpdateCapacity() {
        // Setup mock to find existing node
        Set<String> mockKeys = new HashSet<>();
        mockKeys.add("nodes:coprocessor:test-node-123");
        when(redisTemplate.keys("nodes:*")).thenReturn(mockKeys);
        when(valueOperations.get("nodes:coprocessor:test-node-123")).thenReturn(testNode);
        
        // Create new capacity
        CapacityMetrics newCapacity = new CapacityMetrics();
        newCapacity.setFreeSlots(20);
        newCapacity.setTotalSlots(40);
        
        // Execute update
        nodeRepository.updateCapacity("test-node-123", newCapacity);
        
        // Verify the node was saved with updated capacity
        verify(valueOperations, times(2)).set(eq("nodes:coprocessor:test-node-123"), any(Node.class));
    }
    
    @Test
    void testUpdateHeartbeat() {
        // Setup mock to find existing node
        Set<String> mockKeys = new HashSet<>();
        mockKeys.add("nodes:coprocessor:test-node-123");
        when(redisTemplate.keys("nodes:*")).thenReturn(mockKeys);
        when(valueOperations.get("nodes:coprocessor:test-node-123")).thenReturn(testNode);
        
        // Execute heartbeat update
        nodeRepository.updateHeartbeat("test-node-123");
        
        // Verify heartbeat key was set with TTL
        String expectedHeartbeatKey = RedisKeyUtils.heartbeatKey("test-node-123");
        verify(valueOperations).set(eq(expectedHeartbeatKey), anyLong(), eq(35L), eq(TimeUnit.SECONDS));
    }
    
    @Test
    void testSetMaintenanceMode() {
        // Setup mock to find existing node
        Set<String> mockKeys = new HashSet<>();
        mockKeys.add("nodes:coprocessor:test-node-123");
        when(redisTemplate.keys("nodes:*")).thenReturn(mockKeys);
        when(valueOperations.get("nodes:coprocessor:test-node-123")).thenReturn(testNode);
        
        // Execute maintenance mode set
        nodeRepository.setMaintenanceMode("test-node-123", true);
        
        // Verify maintenance key was set
        String expectedMaintenanceKey = RedisKeyUtils.maintenanceKey("test-node-123");
        verify(valueOperations).set(expectedMaintenanceKey, "true");
        
        // Verify node was saved with maintenance status
        verify(valueOperations, times(2)).set(eq("nodes:coprocessor:test-node-123"), any(Node.class));
    }
    
    @Test
    void testIsInMaintenanceMode() {
        String expectedMaintenanceKey = RedisKeyUtils.maintenanceKey("test-node-123");
        when(redisTemplate.hasKey(expectedMaintenanceKey)).thenReturn(true);
        
        boolean result = nodeRepository.isInMaintenanceMode("test-node-123");
        
        assertTrue(result);
        verify(redisTemplate).hasKey(expectedMaintenanceKey);
    }
    
    @Test
    void testDeleteById() {
        // Setup mock to find existing node
        Set<String> mockKeys = new HashSet<>();
        mockKeys.add("nodes:coprocessor:test-node-123");
        when(redisTemplate.keys("nodes:*")).thenReturn(mockKeys);
        when(valueOperations.get("nodes:coprocessor:test-node-123")).thenReturn(testNode);
        
        // Execute delete
        nodeRepository.deleteById("test-node-123");
        
        // Verify all related keys were deleted
        verify(redisTemplate).delete("nodes:coprocessor:test-node-123");
        verify(redisTemplate).delete("heartbeats:test-node-123");
        verify(redisTemplate).delete("maintenance:test-node-123");
        verify(setOperations).remove("services:coprocessor", "test-node-123");
    }
    
    @Test
    void testExistsById() {
        // Setup mock to find existing node
        Set<String> mockKeys = new HashSet<>();
        mockKeys.add("nodes:coprocessor:test-node-123");
        when(redisTemplate.keys("nodes:*")).thenReturn(mockKeys);
        when(valueOperations.get("nodes:coprocessor:test-node-123")).thenReturn(testNode);
        
        boolean result = nodeRepository.existsById("test-node-123");
        
        assertTrue(result);
    }
}