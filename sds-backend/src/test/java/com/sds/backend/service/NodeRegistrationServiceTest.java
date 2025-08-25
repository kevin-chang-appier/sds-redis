package com.sds.backend.service;

import com.sds.backend.dto.RegisterNodeRequest;
import com.sds.backend.dto.RegisterNodeResponse;
import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.repository.NodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NodeRegistrationServiceTest {

    @Mock
    private NodeRepository nodeRepository;

    @InjectMocks
    private NodeRegistrationService nodeRegistrationService;

    private RegisterNodeRequest validRequest;
    private Map<String, Object> metadata;

    @BeforeEach
    void setUp() {
        metadata = new HashMap<>();
        metadata.put("total_slots", 40);
        metadata.put("free_slots", 40);

        validRequest = new RegisterNodeRequest(
            "test-host",
            "192.168.1.100",
            "coprocessor",
            metadata
        );
    }

    @Test
    void registerNode_WithValidRequest_ShouldSucceed() {
        // Given
        when(nodeRepository.findByHostnameAndServiceType("test-host", "coprocessor"))
            .thenReturn(Optional.empty());
        when(nodeRepository.findById(anyString())).thenReturn(Optional.empty());
        when(nodeRepository.save(any(Node.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertTrue(response.isSuccess());
        assertNotNull(response.getNodeId());
        assertEquals("Node registered successfully", response.getMessage());
        
        verify(nodeRepository).save(argThat(node -> 
            "test-host".equals(node.getHostname()) &&
            "192.168.1.100".equals(node.getIpAddress()) &&
            "coprocessor".equals(node.getServiceType()) &&
            NodeStatus.ACTIVE.equals(node.getStatus()) &&
            node.getMetadata().equals(metadata)
        ));
    }

    @Test
    void registerNode_WithAutoDetectedHostnameAndIp_ShouldSucceed() {
        // Given
        RegisterNodeRequest requestWithoutHostAndIp = new RegisterNodeRequest(
            null, null, "coprocessor", metadata
        );
        
        when(nodeRepository.findByHostnameAndServiceType(anyString(), eq("coprocessor")))
            .thenReturn(Optional.empty());
        when(nodeRepository.findById(anyString())).thenReturn(Optional.empty());
        when(nodeRepository.save(any(Node.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(requestWithoutHostAndIp);

        // Then
        assertTrue(response.isSuccess());
        assertNotNull(response.getNodeId());
        
        verify(nodeRepository).save(argThat(node -> 
            node.getHostname() != null && !node.getHostname().isEmpty() &&
            node.getIpAddress() != null && !node.getIpAddress().isEmpty()
        ));
    }

    @Test
    void registerNode_WithDuplicateHostnameAndServiceType_ShouldFail() {
        // Given
        Node existingNode = new Node("existing-id", "test-host", "192.168.1.99", "coprocessor");
        when(nodeRepository.findByHostnameAndServiceType("test-host", "coprocessor"))
            .thenReturn(Optional.of(existingNode));

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertTrue(response.getMessage().contains("already registered"));
        
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void registerNode_WithNullRequest_ShouldFail() {
        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(null);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertEquals("Registration request cannot be null", response.getMessage());
        
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void registerNode_WithEmptyServiceType_ShouldFail() {
        // Given
        validRequest.setServiceType("");

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertEquals("Service type is required", response.getMessage());
        
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void registerNode_WithNullServiceType_ShouldFail() {
        // Given
        validRequest.setServiceType(null);

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertEquals("Service type is required", response.getMessage());
        
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void registerNode_WithTooLongServiceType_ShouldFail() {
        // Given
        validRequest.setServiceType("a".repeat(51)); // 51 characters

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertEquals("Service type cannot exceed 50 characters", response.getMessage());
        
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void registerNode_WithInvalidHostname_ShouldFail() {
        // Given
        validRequest.setHostname("invalid_hostname_with_underscores");

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertEquals("Invalid hostname format", response.getMessage());
        
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void registerNode_WithInvalidIpAddress_ShouldFail() {
        // Given
        validRequest.setIpAddress("999.999.999.999");

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertEquals("Invalid IP address format", response.getMessage());
        
        verify(nodeRepository, never()).save(any(Node.class));
    }

    @Test
    void registerNode_WithValidHostnameFormats_ShouldSucceed() {
        // Test various valid hostname formats
        String[] validHostnames = {
            "host1", "host-1", "host1-test", "a", "host123", "test-host-01"
        };

        for (String hostname : validHostnames) {
            // Given
            validRequest.setHostname(hostname);
            when(nodeRepository.findByHostnameAndServiceType(hostname, "coprocessor"))
                .thenReturn(Optional.empty());
            when(nodeRepository.findById(anyString())).thenReturn(Optional.empty());
            when(nodeRepository.save(any(Node.class))).thenAnswer(invocation -> invocation.getArgument(0));

            // When
            RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

            // Then
            assertTrue(response.isSuccess(), "Failed for hostname: " + hostname);
            
            reset(nodeRepository);
        }
    }

    @Test
    void registerNode_WithValidIpAddresses_ShouldSucceed() {
        // Test various valid IP address formats
        String[] validIpAddresses = {
            "0.0.0.0", "127.0.0.1", "192.168.1.1", "255.255.255.255", "10.0.0.1"
        };

        for (String ipAddress : validIpAddresses) {
            // Given
            validRequest.setIpAddress(ipAddress);
            when(nodeRepository.findByHostnameAndServiceType("test-host", "coprocessor"))
                .thenReturn(Optional.empty());
            when(nodeRepository.findById(anyString())).thenReturn(Optional.empty());
            when(nodeRepository.save(any(Node.class))).thenAnswer(invocation -> invocation.getArgument(0));

            // When
            RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

            // Then
            assertTrue(response.isSuccess(), "Failed for IP address: " + ipAddress);
            
            reset(nodeRepository);
        }
    }

    @Test
    void registerNode_WithRepositoryException_ShouldFail() {
        // Given
        when(nodeRepository.findByHostnameAndServiceType("test-host", "coprocessor"))
            .thenReturn(Optional.empty());
        when(nodeRepository.findById(anyString())).thenReturn(Optional.empty());
        when(nodeRepository.save(any(Node.class))).thenThrow(new RuntimeException("Database error"));

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertFalse(response.isSuccess());
        assertNull(response.getNodeId());
        assertTrue(response.getMessage().contains("Registration failed"));
        assertTrue(response.getMessage().contains("Database error"));
    }

    @Test
    void deregisterNode_WithValidNodeId_ShouldSucceed() {
        // Given
        String nodeId = "test-node-id";
        when(nodeRepository.deleteById(nodeId)).thenReturn(true);

        // When
        boolean result = nodeRegistrationService.deregisterNode(nodeId);

        // Then
        assertTrue(result);
        verify(nodeRepository).deleteById(nodeId);
    }

    @Test
    void deregisterNode_WithNonExistentNodeId_ShouldFail() {
        // Given
        String nodeId = "non-existent-id";
        when(nodeRepository.deleteById(nodeId)).thenReturn(false);

        // When
        boolean result = nodeRegistrationService.deregisterNode(nodeId);

        // Then
        assertFalse(result);
        verify(nodeRepository).deleteById(nodeId);
    }

    @Test
    void deregisterNode_WithNullNodeId_ShouldFail() {
        // When
        boolean result = nodeRegistrationService.deregisterNode(null);

        // Then
        assertFalse(result);
        verify(nodeRepository, never()).deleteById(any());
    }

    @Test
    void deregisterNode_WithEmptyNodeId_ShouldFail() {
        // When
        boolean result = nodeRegistrationService.deregisterNode("");

        // Then
        assertFalse(result);
        verify(nodeRepository, never()).deleteById(any());
    }

    @Test
    void deregisterNode_WithRepositoryException_ShouldFail() {
        // Given
        String nodeId = "test-node-id";
        when(nodeRepository.deleteById(nodeId)).thenThrow(new RuntimeException("Database error"));

        // When
        boolean result = nodeRegistrationService.deregisterNode(nodeId);

        // Then
        assertFalse(result);
        verify(nodeRepository).deleteById(nodeId);
    }

    @Test
    void registerNode_WithUniqueIdGeneration_ShouldHandleCollisions() {
        // Given
        when(nodeRepository.findByHostnameAndServiceType("test-host", "coprocessor"))
            .thenReturn(Optional.empty());
        
        // Simulate UUID collision on first attempt
        when(nodeRepository.findById(anyString()))
            .thenReturn(Optional.of(new Node())) // First call returns existing node
            .thenReturn(Optional.empty()); // Second call returns empty
        
        when(nodeRepository.save(any(Node.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        RegisterNodeResponse response = nodeRegistrationService.registerNode(validRequest);

        // Then
        assertTrue(response.isSuccess());
        assertNotNull(response.getNodeId());
        
        // Verify that findById was called multiple times due to collision handling
        verify(nodeRepository, atLeast(2)).findById(anyString());
    }
}