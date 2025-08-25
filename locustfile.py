#!/usr/bin/env python3
"""
Locust load testing script for SDS Backend API

This script simulates:
1. 500 nodes registering with the SDS backend
2. Continuous capacity updates every second for all nodes
3. Listing all node capacities at 50 QPS

Usage:
    locust -f locustfile.py --host=http://localhost:8080
"""

import random
import time
import json
from typing import Dict, List, Optional
from locust import HttpUser, task, between, events
from locust.runners import MasterRunner, WorkerRunner


class SDSNodeSimulator(HttpUser):
    """Simulates SDS nodes performing registration, heartbeats, and capacity updates"""
    
    wait_time = between(0.8, 1.2)  # Wait 0.8-1.2 seconds between tasks
    
    def __init__(self, *args, **kwargs):
        super().__init__(*args, **kwargs)
        self.node_id: Optional[str] = None
        self.hostname: Optional[str] = None
        self.ip_address: Optional[str] = None
        self.total_slots: int = 40
        self.current_free_slots: int = 40
        self.registered: bool = False
        
    def on_start(self):
        """Called when a user starts - register the node"""
        self.hostname = f"load-test-node-{random.randint(1000, 9999)}"
        self.ip_address = f"192.168.{random.randint(1, 254)}.{random.randint(1, 254)}"
        self.register_node()
    
    def on_stop(self):
        """Called when a user stops - deregister the node"""
        if self.node_id:
            self.deregister_node()
    
    def register_node(self):
        """Register this simulated node with the SDS backend"""
        registration_data = {
            "hostname": self.hostname,
            "ipAddress": self.ip_address,
            "serviceType": "coprocessor",
            "metadata": {
                "total_slots": self.total_slots,
                "free_slots": self.current_free_slots,
                "cpu_usage": round(random.uniform(0.1, 0.3), 2),
                "memory_usage": round(random.uniform(0.2, 0.4), 2),
                "version": "1.0.0-loadtest"
            }
        }
        
        with self.client.post(
            "/api/v1/nodes",
            json=registration_data,
            catch_response=True,
            name="register_node"
        ) as response:
            if response.status_code == 201:
                try:
                    result = response.json()
                    if result.get("success") and result.get("nodeId"):
                        self.node_id = result["nodeId"]
                        self.registered = True
                        response.success()
                    else:
                        response.failure(f"Registration failed: {result.get('message', 'Unknown error')}")
                except json.JSONDecodeError:
                    response.failure("Invalid JSON response")
            else:
                response.failure(f"Registration failed with status {response.status_code}")
    
    def deregister_node(self):
        """Deregister this node from the SDS backend"""
        if not self.node_id:
            return
            
        with self.client.delete(
            f"/api/v1/nodes/{self.node_id}",
            catch_response=True,
            name="deregister_node"
        ) as response:
            if response.status_code == 204:
                response.success()
                self.registered = False
            else:
                response.failure(f"Deregistration failed with status {response.status_code}")
    
    @task(10)
    def update_capacity(self):
        """Update node capacity - simulates dynamic workload changes"""
        if not self.registered or not self.node_id:
            return
        
        # Simulate capacity changes
        self.current_free_slots = random.randint(0, self.total_slots)
        cpu_usage = round(random.uniform(0.1, 0.9), 2)
        memory_usage = round(random.uniform(0.2, 0.8), 2)
        
        capacity_data = {
            "freeSlots": self.current_free_slots,
            "totalSlots": self.total_slots,
            "cpuUsage": cpu_usage,
            "memoryUsage": memory_usage
        }
        
        with self.client.put(
            f"/api/v1/nodes/{self.node_id}/capacity",
            json=capacity_data,
            catch_response=True,
            name="update_capacity"
        ) as response:
            if response.status_code == 200:
                response.success()
            else:
                response.failure(f"Capacity update failed with status {response.status_code}")
    
    @task(1)
    def send_heartbeat(self):
        """Send heartbeat with optional capacity metrics"""
        if not self.registered or not self.node_id:
            return
        
        # Sometimes include capacity metrics with heartbeat
        heartbeat_data = None
        if random.random() < 0.3:  # 30% chance to include metrics
            heartbeat_data = {
                "freeSlots": self.current_free_slots,
                "totalSlots": self.total_slots,
                "cpuUsage": round(random.uniform(0.1, 0.9), 2),
                "memoryUsage": round(random.uniform(0.2, 0.8), 2)
            }
        
        with self.client.post(
            f"/api/v1/nodes/{self.node_id}/heartbeat",
            json=heartbeat_data,
            catch_response=True,
            name="send_heartbeat"
        ) as response:
            if response.status_code == 200:
                response.success()
            else:
                response.failure(f"Heartbeat failed with status {response.status_code}")


class SDSCapacityReader(HttpUser):
    """Simulates clients reading node capacity information at high QPS"""
    
    wait_time = between(0.01, 0.05)  # Very short wait to achieve high QPS
    weight = 1  # Lower weight compared to node simulators
    
    @task(20)
    def list_all_nodes(self):
        """List all nodes - simulates capacity monitoring"""
        with self.client.get(
            "/api/v1/nodes",
            catch_response=True,
            name="list_all_nodes"
        ) as response:
            if response.status_code == 200:
                try:
                    nodes = response.json()
                    response.success()
                except json.JSONDecodeError:
                    response.failure("Invalid JSON response")
            else:
                response.failure(f"List nodes failed with status {response.status_code}")
    
    @task(15)
    def list_coprocessor_nodes(self):
        """List coprocessor nodes specifically"""
        with self.client.get(
            "/api/v1/nodes?serviceType=coprocessor",
            catch_response=True,
            name="list_coprocessor_nodes"
        ) as response:
            if response.status_code == 200:
                try:
                    nodes = response.json()
                    response.success()
                except json.JSONDecodeError:
                    response.failure("Invalid JSON response")
            else:
                response.failure(f"List coprocessor nodes failed with status {response.status_code}")
    
    @task(10)
    def discover_services(self):
        """Discover available services"""
        with self.client.get(
            "/api/v1/discovery/services",
            catch_response=True,
            name="discover_services"
        ) as response:
            if response.status_code == 200:
                response.success()
            else:
                response.failure(f"Service discovery failed with status {response.status_code}")
    
    @task(8)
    def find_nodes_with_capacity(self):
        """Find nodes with available capacity"""
        min_slots = random.randint(1, 10)
        with self.client.get(
            f"/api/v1/discovery/capacity?serviceType=coprocessor&minFreeSlots={min_slots}",
            catch_response=True,
            name="find_nodes_with_capacity"
        ) as response:
            if response.status_code == 200:
                response.success()
            else:
                response.failure(f"Capacity discovery failed with status {response.status_code}")
    
    @task(5)
    def get_cluster_health(self):
        """Get cluster health summary"""
        with self.client.get(
            "/api/v1/discovery/health",
            catch_response=True,
            name="get_cluster_health"
        ) as response:
            if response.status_code == 200:
                response.success()
            else:
                response.failure(f"Cluster health check failed with status {response.status_code}")


class SDSTaskScheduler(HttpUser):
    """Simulates task scheduling operations"""
    
    wait_time = between(2, 5)  # Less frequent task operations
    weight = 1  # Lower weight
    
    @task(5)
    def assign_task(self):
        """Assign a task to an available node"""
        task_data = {
            "taskId": f"task-{random.randint(10000, 99999)}-{int(time.time())}",
            "requiredSlots": random.randint(1, 10),
            "serviceType": "coprocessor"
        }
        
        with self.client.post(
            "/api/v1/tasks/assign",
            json=task_data,
            catch_response=True,
            name="assign_task"
        ) as response:
            if response.status_code == 200:
                response.success()
            elif response.status_code == 409:
                # Insufficient capacity is expected under load
                response.success()
            else:
                response.failure(f"Task assignment failed with status {response.status_code}")
    
    @task(3)
    def get_cluster_capacity(self):
        """Get cluster capacity summary"""
        with self.client.get(
            "/api/v1/tasks/cluster/capacity?serviceType=coprocessor",
            catch_response=True,
            name="get_cluster_capacity"
        ) as response:
            if response.status_code == 200:
                response.success()
            else:
                response.failure(f"Cluster capacity check failed with status {response.status_code}")


# Event handlers for monitoring
@events.test_start.add_listener
def on_test_start(environment, **kwargs):
    """Called when the test starts"""
    print("🚀 Starting SDS Backend Load Test")
    print(f"Target: {environment.host}")
    print("Test scenarios:")
    print("  - 500 nodes registering and updating capacity")
    print("  - High-frequency capacity monitoring (50 QPS target)")
    print("  - Task scheduling operations")


@events.test_stop.add_listener
def on_test_stop(environment, **kwargs):
    """Called when the test stops"""
    print("🏁 SDS Backend Load Test completed")


# Custom user classes with different weights to achieve desired load distribution
class HighVolumeNodeSimulator(SDSNodeSimulator):
    """High volume node simulator - represents the 500 nodes"""
    weight = 10  # Higher weight to get more instances


class CapacityMonitor(SDSCapacityReader):
    """Capacity monitoring - targets 50 QPS"""
    weight = 3


class TaskManager(SDSTaskScheduler):
    """Task scheduling operations"""
    weight = 1
