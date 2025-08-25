package com.sds.backend.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Properties;

/**
 * Service for monitoring Redis connection health and providing connection status
 */
@Service
public class RedisHealthService {
    
    private static final Logger logger = LoggerFactory.getLogger(RedisHealthService.class);
    private static final String HEALTH_CHECK_KEY = "health:check";
    private static final String HEALTH_CHECK_VALUE = "ok";
    
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;
    
    /**
     * Check if Redis connection is healthy
     */
    public boolean isHealthy() {
        try {
            // Perform a simple ping operation
            redisTemplate.opsForValue().set(HEALTH_CHECK_KEY, HEALTH_CHECK_VALUE);
            Object result = redisTemplate.opsForValue().get(HEALTH_CHECK_KEY);
            
            boolean healthy = HEALTH_CHECK_VALUE.equals(result);
            if (healthy) {
                // Clean up the health check key
                redisTemplate.delete(HEALTH_CHECK_KEY);
            }
            
            return healthy;
        } catch (Exception e) {
            logger.warn("Redis health check failed: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Get detailed connection information
     */
    public RedisConnectionInfo getConnectionInfo() {
        RedisConnectionInfo info = new RedisConnectionInfo();
        
        try {
            // Test basic connectivity
            info.setConnected(isHealthy());
            
            if (info.isConnected()) {
                // Get database size
                Long dbSize = redisTemplate.execute((org.springframework.data.redis.core.RedisCallback<Long>) connection -> connection.dbSize());
                info.setDatabaseSize(dbSize != null ? dbSize : 0);
                
                // Get memory info if available
                try {
                    Properties memoryProps = redisTemplate.execute((org.springframework.data.redis.core.RedisCallback<Properties>) connection -> {
                        return connection.info("memory");
                    });
                    if (memoryProps != null) {
                        info.setMemoryInfo(memoryProps.toString());
                    }
                } catch (Exception e) {
                    logger.debug("Could not retrieve memory info: {}", e.getMessage());
                }
            }
            
        } catch (Exception e) {
            logger.error("Error getting Redis connection info: {}", e.getMessage());
            info.setConnected(false);
            info.setError(e.getMessage());
        }
        
        return info;
    }
    
    /**
     * Data class for Redis connection information
     */
    public static class RedisConnectionInfo {
        private boolean connected;
        private long databaseSize;
        private String memoryInfo;
        private String error;
        
        public boolean isConnected() { return connected; }
        public void setConnected(boolean connected) { this.connected = connected; }
        
        public long getDatabaseSize() { return databaseSize; }
        public void setDatabaseSize(long databaseSize) { this.databaseSize = databaseSize; }
        
        public String getMemoryInfo() { return memoryInfo; }
        public void setMemoryInfo(String memoryInfo) { this.memoryInfo = memoryInfo; }
        
        public String getError() { return error; }
        public void setError(String error) { this.error = error; }
    }
}