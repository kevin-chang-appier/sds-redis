package com.sds.backend.service;

import com.sds.backend.config.TestRedisConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Unit tests for RedisHealthService using embedded Redis
 */
@SpringBootTest
@Import(TestRedisConfig.class)
@TestPropertySource(properties = {
    "sds.redis.host=localhost",
    "sds.redis.port=6370"
})
class RedisHealthServiceTest {
    
    @Autowired
    private RedisHealthService redisHealthService;
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    @BeforeEach
    void setUp() {
        // Clean up Redis before each test
        redisTemplate.getConnectionFactory().getConnection().flushAll();
    }
    
    @Test
    void testIsHealthy() {
        // Redis should be healthy with embedded server
        assertTrue(redisHealthService.isHealthy());
    }
    
    @Test
    void testGetConnectionInfo() {
        RedisHealthService.RedisConnectionInfo info = redisHealthService.getConnectionInfo();
        
        assertNotNull(info);
        assertTrue(info.isConnected());
        assertEquals(0, info.getDatabaseSize()); // Empty database
        assertNull(info.getError());
    }
    
    @Test
    void testGetConnectionInfoWithData() {
        // Add some data to Redis
        redisTemplate.opsForValue().set("test:key1", "value1");
        redisTemplate.opsForValue().set("test:key2", "value2");
        
        RedisHealthService.RedisConnectionInfo info = redisHealthService.getConnectionInfo();
        
        assertNotNull(info);
        assertTrue(info.isConnected());
        assertEquals(2, info.getDatabaseSize()); // Two keys added
        assertNull(info.getError());
    }
    
    @Test
    void testHealthCheckCleansUpTestKey() {
        // Perform health check
        assertTrue(redisHealthService.isHealthy());
        
        // Verify health check key is cleaned up
        assertFalse(redisTemplate.hasKey("health:check"));
    }
}