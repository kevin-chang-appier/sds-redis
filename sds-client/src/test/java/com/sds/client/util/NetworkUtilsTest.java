package com.sds.client.util;

import org.junit.Test;

import static org.junit.Assert.*;

public class NetworkUtilsTest {
    
    @Test
    public void testGetHostname() {
        String hostname = NetworkUtils.getHostname();
        assertNotNull("Hostname should not be null", hostname);
        assertFalse("Hostname should not be empty", hostname.isEmpty());
        // Should return either actual hostname or fallback
        assertTrue("Should be valid hostname or fallback", 
            hostname.length() > 0 && (hostname.equals("unknown-host") || !hostname.contains(" ")));
    }
    
    @Test
    public void testGetIpAddress() {
        String ipAddress = NetworkUtils.getIpAddress();
        assertNotNull("IP address should not be null", ipAddress);
        assertFalse("IP address should not be empty", ipAddress.isEmpty());
        // Should return either actual IP or localhost fallback
        assertTrue("Should be valid IP address or fallback", 
            ipAddress.equals("127.0.0.1") || ipAddress.matches("\\d+\\.\\d+\\.\\d+\\.\\d+"));
    }
}