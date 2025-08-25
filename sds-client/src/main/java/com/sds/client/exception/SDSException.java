package com.sds.client.exception;

/**
 * Base exception for SDS client operations
 */
public class SDSException extends Exception {
    
    public SDSException(String message) {
        super(message);
    }
    
    public SDSException(String message, Throwable cause) {
        super(message, cause);
    }
}