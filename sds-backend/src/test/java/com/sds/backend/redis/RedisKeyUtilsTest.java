package com.sds.backend.redis;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for RedisKeyUtils
 */
class RedisKeyUtilsTest {
    
    @Test
    void testNodeKey() {
        String key = RedisKeyUtils.nodeKey("coprocessor", "uuid-123");
        assertEquals("nodes:coprocessor:uuid-123", key);
    }
    
    @Test
    void testServiceKey() {
        String key = RedisKeyUtils.serviceKey("coprocessor");
        assertEquals("services:coprocessor", key);
    }
    
    @Test
    void testHeartbeatKey() {
        String key = RedisKeyUtils.heartbeatKey("uuid-123");
        assertEquals("heartbeats:uuid-123", key);
    }
    
    @Test
    void testMaintenanceKey() {
        String key = RedisKeyUtils.maintenanceKey("uuid-123");
        assertEquals("maintenance:uuid-123", key);
    }
    
    @Test
    void testNodePattern() {
        String pattern = RedisKeyUtils.nodePattern("coprocessor");
        assertEquals("nodes:coprocessor:*", pattern);
    }
    
    @Test
    void testAllNodesPattern() {
        String pattern = RedisKeyUtils.allNodesPattern();
        assertEquals("nodes:*", pattern);
    }
    
    @Test
    void testExtractNodeId() {
        String nodeId = RedisKeyUtils.extractNodeId("nodes:coprocessor:uuid-123");
        assertEquals("uuid-123", nodeId);
    }
    
    @Test
    void testExtractNodeIdWithComplexId() {
        String nodeId = RedisKeyUtils.extractNodeId("nodes:web-service:server-01-uuid-456");
        assertEquals("server-01-uuid-456", nodeId);
    }
    
    @Test
    void testExtractServiceType() {
        String serviceType = RedisKeyUtils.extractServiceType("nodes:coprocessor:uuid-123");
        assertEquals("coprocessor", serviceType);
    }
    
    @Test
    void testExtractServiceTypeWithComplexType() {
        String serviceType = RedisKeyUtils.extractServiceType("nodes:web-service:uuid-123");
        assertEquals("web-service", serviceType);
    }
    
    @Test
    void testExtractNodeIdInvalidFormat() {
        assertThrows(IllegalArgumentException.class, () -> {
            RedisKeyUtils.extractNodeId("invalid:key");
        });
    }
    
    @Test
    void testExtractServiceTypeInvalidFormat() {
        assertThrows(IllegalArgumentException.class, () -> {
            RedisKeyUtils.extractServiceType("invalid");
        });
    }
    
    @Test
    void testIsValidNodeKey() {
        assertTrue(RedisKeyUtils.isValidNodeKey("nodes:coprocessor:uuid-123"));
        assertTrue(RedisKeyUtils.isValidNodeKey("nodes:web-service:server-01"));
        
        assertFalse(RedisKeyUtils.isValidNodeKey("services:coprocessor"));
        assertFalse(RedisKeyUtils.isValidNodeKey("heartbeats:uuid-123"));
        assertFalse(RedisKeyUtils.isValidNodeKey("invalid:key"));
        assertFalse(RedisKeyUtils.isValidNodeKey("nodes:only-two-parts"));
        assertFalse(RedisKeyUtils.isValidNodeKey(null));
        assertFalse(RedisKeyUtils.isValidNodeKey(""));
    }
}