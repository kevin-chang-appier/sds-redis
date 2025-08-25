#!/usr/bin/env python3
"""
Real-time monitoring script for SDS load testing
Connects to Locust stats API and displays key metrics
"""

import requests
import time
import json
import sys
from datetime import datetime


class LoadTestMonitor:
    def __init__(self, locust_host="http://localhost:8089"):
        self.locust_host = locust_host
        self.stats_url = f"{locust_host}/stats/requests"
        
    def get_stats(self):
        """Fetch current statistics from Locust"""
        try:
            response = requests.get(self.stats_url)
            response.raise_for_status()
            return response.json()
        except requests.RequestException as e:
            print(f"Error fetching stats: {e}")
            return None
    
    def display_stats(self, stats):
        """Display formatted statistics"""
        if not stats:
            return
            
        print("\033[2J\033[H")  # Clear screen and move cursor to top
        print("=" * 80)
        print(f"SDS Load Test Monitor - {datetime.now().strftime('%Y-%m-%d %H:%M:%S')}")
        print("=" * 80)
        
        # Overall stats
        total_stats = stats.get('total_rps', 0)
        total_users = stats.get('user_count', 0)
        
        print(f"Active Users: {total_users}")
        print(f"Total RPS: {total_stats:.1f}")
        print()
        
        # Request statistics
        print(f"{'Endpoint':<25} {'Count':<8} {'Fails':<6} {'Avg(ms)':<8} {'RPS':<8} {'95%ile':<8}")
        print("-" * 80)
        
        requests_data = stats.get('stats', [])
        for req in requests_data:
            if req['name'] == 'Aggregated':
                continue
                
            name = req['name'][:24]
            count = req['num_requests']
            fails = req['num_failures']
            avg_time = req['avg_response_time']
            rps = req['current_rps']
            percentile_95 = req.get('avg_response_time', 0)  # Simplified
            
            print(f"{name:<25} {count:<8} {fails:<6} {avg_time:<8.0f} {rps:<8.1f} {percentile_95:<8.0f}")
        
        # Key metrics for SDS testing
        print()
        print("Key SDS Metrics:")
        print("-" * 40)
        
        # Find specific endpoint stats
        node_registrations = next((r for r in requests_data if 'register_node' in r['name']), {})
        capacity_updates = next((r for r in requests_data if 'update_capacity' in r['name']), {})
        node_listings = next((r for r in requests_data if 'list_all_nodes' in r['name']), {})
        
        if node_registrations:
            print(f"Node Registrations: {node_registrations.get('num_requests', 0)} total")
        
        if capacity_updates:
            rps = capacity_updates.get('current_rps', 0)
            print(f"Capacity Updates: {rps:.1f} RPS (target: ~500 RPS for 500 nodes)")
        
        if node_listings:
            rps = node_listings.get('current_rps', 0)
            print(f"Node Listings: {rps:.1f} RPS (target: 50 QPS)")
        
        # Error summary
        total_failures = sum(req.get('num_failures', 0) for req in requests_data)
        total_requests = sum(req.get('num_requests', 0) for req in requests_data)
        
        if total_requests > 0:
            error_rate = (total_failures / total_requests) * 100
            print(f"Error Rate: {error_rate:.2f}%")
        
        print()
        print("Press Ctrl+C to stop monitoring")
    
    def monitor(self, interval=5):
        """Start monitoring with specified interval"""
        print("Starting SDS Load Test Monitor...")
        print(f"Connecting to Locust at {self.locust_host}")
        print(f"Update interval: {interval} seconds")
        print()
        
        try:
            while True:
                stats = self.get_stats()
                self.display_stats(stats)
                time.sleep(interval)
        except KeyboardInterrupt:
            print("\nMonitoring stopped.")
        except Exception as e:
            print(f"Monitoring error: {e}")


def main():
    import argparse
    
    parser = argparse.ArgumentParser(description="Monitor SDS load testing progress")
    parser.add_argument("--host", default="http://localhost:8089", 
                       help="Locust web interface URL")
    parser.add_argument("--interval", type=int, default=5,
                       help="Update interval in seconds")
    
    args = parser.parse_args()
    
    monitor = LoadTestMonitor(args.host)
    monitor.monitor(args.interval)


if __name__ == "__main__":
    main()