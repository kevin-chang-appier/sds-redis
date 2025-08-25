package com.sds.backend.controller;

import com.sds.backend.model.Node;
import com.sds.backend.model.NodeStatus;
import com.sds.backend.repository.NodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * REST controller for service discovery operations
 */
@RestController
@RequestMapping("/api/v1/discovery")
public class ServiceDiscoveryController {

    @Autowired
    private NodeRepository nodeRepository;

    /**
     * Discover active nodes by service type
     * GET /api/v1/discovery/services/{serviceType}
     */
    @GetMapping("/services/{serviceType}")
    public ResponseEntity<List<Node>> discoverServiceNodes(
            @PathVariable String serviceType,
            @RequestParam(defaultValue = "false") boolean includeInactive,
            @RequestParam(defaultValue = "false") boolean includeMaintenance,
            @RequestParam(required = false) String sortBy,
            @RequestParam(defaultValue = "asc") String sortOrder) {
        
        try {
            List<Node> nodes;
            
            if (includeInactive) {
                // Get all nodes regardless of status
                nodes = nodeRepository.findByServiceType(serviceType);
            } else {
                // Get only active nodes
                nodes = nodeRepository.findActiveByServiceType(serviceType);
            }

            // Filter out maintenance nodes if not requested
            if (!includeMaintenance) {
                nodes = nodes.stream()
                    .filter(node -> !nodeRepository.isInMaintenanceMode(node.getNodeId()))
                    .collect(Collectors.toList());
            }

            // Apply sorting if requested
            if (sortBy != null) {
                nodes = applySorting(nodes, sortBy, sortOrder);
            }

            return ResponseEntity.ok(nodes);
        } catch (Exception e) {
            return ResponseEntity.status(500).build();
        }
    }

    /**
     * Get all available service types
     * GET /api/v1/discovery/services
     */
    @GetMapping("/services")
    public ResponseEntity<List<String>> getAvailableServices() {
        try {
            List<Node> allNodes = nodeRepository.findAll();
            List<String> serviceTypes = allNodes.stream()
                .filter(node -> NodeStatus.ACTIVE.equals(node.getStatus()))
                .filter(node -> !nodeRepository.isInMaintenanceMode(node.getNodeId()))
                .map(Node::getServiceType)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

            return ResponseEntity.ok(serviceTypes);
        } catch (Exception e) {
            return ResponseEntity.status(500).build();
        }
    }

    /**
     * Get detailed information about a specific node
     * GET /api/v1/discovery/nodes/{nodeId}
     */
    @GetMapping("/nodes/{nodeId}")
    public ResponseEntity<Node> getNodeDetails(@PathVariable String nodeId) {
        try {
            Optional<Node> nodeOpt = nodeRepository.findById(nodeId);
            
            if (nodeOpt.isPresent()) {
                return ResponseEntity.ok(nodeOpt.get());
            } else {
                return ResponseEntity.notFound().build();
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).build();
        }
    }

    /**
     * Find nodes with available capacity for task assignment
     * GET /api/v1/discovery/capacity
     */
    @GetMapping("/capacity")
    public ResponseEntity<List<Node>> findNodesWithCapacity(
            @RequestParam(required = false) String serviceType,
            @RequestParam(defaultValue = "1") int minFreeSlots,
            @RequestParam(defaultValue = "capacity") String sortBy,
            @RequestParam(defaultValue = "desc") String sortOrder) {
        
        try {
            List<Node> nodes;
            
            if (serviceType != null && !serviceType.trim().isEmpty()) {
                nodes = nodeRepository.findActiveByServiceType(serviceType.trim());
            } else {
                nodes = nodeRepository.findAll().stream()
                    .filter(node -> NodeStatus.ACTIVE.equals(node.getStatus()))
                    .collect(Collectors.toList());
            }

            // Filter nodes with sufficient capacity and not in maintenance
            nodes = nodes.stream()
                .filter(node -> !nodeRepository.isInMaintenanceMode(node.getNodeId()))
                .filter(node -> {
                    if (node.getCapacityMetrics() != null) {
                        return node.getCapacityMetrics().getFreeSlots() >= minFreeSlots;
                    }
                    return false;
                })
                .collect(Collectors.toList());

            // Apply sorting
            nodes = applySorting(nodes, sortBy, sortOrder);

            return ResponseEntity.ok(nodes);
        } catch (Exception e) {
            return ResponseEntity.status(500).build();
        }
    }

    /**
     * Get cluster health summary
     * GET /api/v1/discovery/health
     */
    @GetMapping("/health")
    public ResponseEntity<ClusterHealthSummary> getClusterHealth() {
        try {
            List<Node> allNodes = nodeRepository.findAll();
            
            int activeNodes = 0;
            int inactiveNodes = 0;
            int maintenanceNodes = 0;
            int totalSlots = 0;
            int freeSlots = 0;

            for (Node node : allNodes) {
                if (nodeRepository.isInMaintenanceMode(node.getNodeId())) {
                    maintenanceNodes++;
                } else if (NodeStatus.ACTIVE.equals(node.getStatus())) {
                    activeNodes++;
                } else {
                    inactiveNodes++;
                }

                if (node.getCapacityMetrics() != null) {
                    totalSlots += node.getCapacityMetrics().getTotalSlots();
                    freeSlots += node.getCapacityMetrics().getFreeSlots();
                }
            }

            ClusterHealthSummary summary = new ClusterHealthSummary(
                activeNodes, inactiveNodes, maintenanceNodes, totalSlots, freeSlots
            );

            return ResponseEntity.ok(summary);
        } catch (Exception e) {
            return ResponseEntity.status(500).build();
        }
    }

    /**
     * Apply sorting to the list of nodes
     */
    private List<Node> applySorting(List<Node> nodes, String sortBy, String sortOrder) {
        boolean ascending = "asc".equalsIgnoreCase(sortOrder);

        switch (sortBy.toLowerCase()) {
            case "hostname":
                return nodes.stream()
                    .sorted((n1, n2) -> ascending ? 
                        n1.getHostname().compareTo(n2.getHostname()) :
                        n2.getHostname().compareTo(n1.getHostname()))
                    .collect(Collectors.toList());
                    
            case "capacity":
            case "freeslots":
                return nodes.stream()
                    .sorted((n1, n2) -> {
                        int slots1 = n1.getCapacityMetrics() != null ? n1.getCapacityMetrics().getFreeSlots() : 0;
                        int slots2 = n2.getCapacityMetrics() != null ? n2.getCapacityMetrics().getFreeSlots() : 0;
                        return ascending ? Integer.compare(slots1, slots2) : Integer.compare(slots2, slots1);
                    })
                    .collect(Collectors.toList());
                    
            case "utilization":
                return nodes.stream()
                    .sorted((n1, n2) -> {
                        double util1 = n1.getCapacityMetrics() != null ? n1.getCapacityMetrics().getSlotUtilization() : 0.0;
                        double util2 = n2.getCapacityMetrics() != null ? n2.getCapacityMetrics().getSlotUtilization() : 0.0;
                        return ascending ? Double.compare(util1, util2) : Double.compare(util2, util1);
                    })
                    .collect(Collectors.toList());
                    
            case "registered":
                return nodes.stream()
                    .sorted((n1, n2) -> ascending ? 
                        n1.getRegisteredAt().compareTo(n2.getRegisteredAt()) :
                        n2.getRegisteredAt().compareTo(n1.getRegisteredAt()))
                    .collect(Collectors.toList());
                    
            default:
                return nodes; // No sorting applied
        }
    }

    /**
     * Data class for cluster health summary
     */
    public static class ClusterHealthSummary {
        private final int activeNodes;
        private final int inactiveNodes;
        private final int maintenanceNodes;
        private final int totalSlots;
        private final int freeSlots;
        private final double clusterUtilization;

        public ClusterHealthSummary(int activeNodes, int inactiveNodes, int maintenanceNodes, 
                                  int totalSlots, int freeSlots) {
            this.activeNodes = activeNodes;
            this.inactiveNodes = inactiveNodes;
            this.maintenanceNodes = maintenanceNodes;
            this.totalSlots = totalSlots;
            this.freeSlots = freeSlots;
            this.clusterUtilization = totalSlots > 0 ? (double)(totalSlots - freeSlots) / totalSlots : 0.0;
        }

        // Getters
        public int getActiveNodes() { return activeNodes; }
        public int getInactiveNodes() { return inactiveNodes; }
        public int getMaintenanceNodes() { return maintenanceNodes; }
        public int getTotalNodes() { return activeNodes + inactiveNodes + maintenanceNodes; }
        public int getTotalSlots() { return totalSlots; }
        public int getFreeSlots() { return freeSlots; }
        public int getUsedSlots() { return totalSlots - freeSlots; }
        public double getClusterUtilization() { return clusterUtilization; }
    }
}