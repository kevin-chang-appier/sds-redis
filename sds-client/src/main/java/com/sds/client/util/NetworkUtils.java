package com.sds.client.util;

import java.net.InetAddress;
import java.net.UnknownHostException;

/**
 * Utility class for network-related operations
 */
public class NetworkUtils {
    
    /**
     * Get the local hostname
     */
    public static String getHostname() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            return "unknown-host";
        }
    }
    
    /**
     * Get the local IP address
     */
    public static String getIpAddress() {
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
            return "127.0.0.1";
        }
    }
}