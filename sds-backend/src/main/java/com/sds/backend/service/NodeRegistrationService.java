package com.sds.backend.service;

import com.sds.backend.dto.RegisterNodeRequest;
import com.sds.backend.dto.RegisterNodeResponse;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.repository.NodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Service responsible for node registration and deregistration operations
 */
@Service
public class NodeRegistrationService {
    
    private static final Pattern IP_PATTERN = Pattern.compile(
        "^((25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)\\.){3}(25[0-5]|2[0-4][0-9]|[01]?[0-9][0-9]?)$"
    );
    
    private static final Pattern HOSTNAME_PATTERN = Pattern.compile(
        "^[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?$"
    );
    
    @Autowired
    private NodeRepository nodeRepository;
    
    /**
     * Register a new node with the service discovery system
     * @param request The registration request containing node details
     * @return RegisterNodeResponse with success status and node ID
     */
    public RegisterNodeResponse registerNode(RegisterNodeRequest request) {
        try {
            // Validate the registration request
            String validationError = validateRegistrationRequest(request);
            if (validationError != null) {
                return RegisterNodeResponse.failure(validationError);
            }
            
            // Auto-detect hostname and IP if not provided
            String hostname = detectHostname(request.getHostname());
            String ipAddress = detectIpAddress(request.getIpAddress());
            
            // Check for duplicate registration (same hostname + service type)
            if (isDuplicateRegistration(hostname, request.getServiceType())) {
                return RegisterNodeResponse.failure(
                    "Node with hostname '" + hostname + "' and service type '" + 
                    request.getServiceType() + "' is already registered"
                );
            }
            
            // Generate unique node ID
            String nodeId = generateUniqueNodeId();
            
            // Create and populate the node
            Node node = new Node(nodeId, hostname, ipAddress, request.getServiceType());
            node.setMetadata(request.getMetadata());
            node.setStatus(NodeStatus.ACTIVE);
            node.setRegisteredAt(LocalDateTime.now());
            node.setLastHeartbeat(LocalDateTime.now());
            
            // Save the node
            Node savedNode = nodeRepository.save(node);
            
            return RegisterNodeResponse.success(savedNode.getNodeId());
            
        } catch (Exception e) {
            return RegisterNodeResponse.failure("Registration failed: " + e.getMessage());
        }
    }
    
    /**
     * Deregister a node from the service discovery system
     * @param nodeId The ID of the node to deregister
     * @return true if deregistration was successful
     */
    public boolean deregisterNode(String nodeId) {
        if (!StringUtils.hasText(nodeId)) {
            return false;
        }
        
        try {
            return nodeRepository.deleteById(nodeId);
        } catch (Exception e) {
            return false;
        }
    }
    
    /**
     * Validate the registration request
     * @param request The registration request to validate
     * @return Error message if validation fails, null if valid
     */
    private String validateRegistrationRequest(RegisterNodeRequest request) {
        if (request == null) {
            return "Registration request cannot be null";
        }
        
        if (!StringUtils.hasText(request.getServiceType())) {
            return "Service type is required";
        }
        
        if (request.getServiceType().length() > 50) {
            return "Service type cannot exceed 50 characters";
        }
        
        // Validate hostname if provided
        if (StringUtils.hasText(request.getHostname())) {
            if (!HOSTNAME_PATTERN.matcher(request.getHostname()).matches()) {
                return "Invalid hostname format";
            }
        }
        
        // Validate IP address if provided
        if (StringUtils.hasText(request.getIpAddress())) {
            if (!IP_PATTERN.matcher(request.getIpAddress()).matches()) {
                return "Invalid IP address format";
            }
        }
        
        return null;
    }
    
    /**
     * Detect hostname, using provided value or auto-detecting
     * @param providedHostname The hostname provided in the request
     * @return The hostname to use
     */
    private String detectHostname(String providedHostname) {
        if (StringUtils.hasText(providedHostname)) {
            return providedHostname;
        }
        
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException e) {
            return "unknown-host-" + System.currentTimeMillis();
        }
    }
    
    /**
     * Detect IP address, using provided value or auto-detecting
     * @param providedIpAddress The IP address provided in the request
     * @return The IP address to use
     */
    private String detectIpAddress(String providedIpAddress) {
        if (StringUtils.hasText(providedIpAddress)) {
            return providedIpAddress;
        }
        
        try {
            return InetAddress.getLocalHost().getHostAddress();
        } catch (UnknownHostException e) {
            return "127.0.0.1";
        }
    }
    
    /**
     * Check if a node with the same hostname and service type is already registered
     * @param hostname The hostname to check
     * @param serviceType The service type to check
     * @return true if a duplicate registration exists
     */
    private boolean isDuplicateRegistration(String hostname, String serviceType) {
        return nodeRepository.findByHostnameAndServiceType(hostname, serviceType).isPresent();
    }
    
    /**
     * Generate a unique node ID
     * @return A unique node identifier
     */
    private String generateUniqueNodeId() {
        String nodeId;
        int attempts = 0;
        final int maxAttempts = 10;
        
        do {
            nodeId = UUID.randomUUID().toString();
            attempts++;
        } while (nodeRepository.findById(nodeId).isPresent() && attempts < maxAttempts);
        
        if (attempts >= maxAttempts) {
            // Fallback to timestamp-based ID if UUID collision persists
            nodeId = "node-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8);
        }
        
        return nodeId;
    }
}