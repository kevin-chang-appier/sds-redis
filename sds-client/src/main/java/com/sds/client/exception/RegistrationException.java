package com.sds.client.exception;

/**
 * Exception thrown during node registration failures
 */
public class RegistrationException extends SDSException {
    
    public RegistrationException(String message) {
        super(message);
    }
    
    public RegistrationException(String message, Throwable cause) {
        super(message, cause);
    }
}