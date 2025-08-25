# SDS Backend Load Testing

This directory contains comprehensive load testing tools for the SDS (Service Discovery System) backend API using [Locust](https://locust.io/).

## Overview

The load testing suite simulates realistic SDS usage patterns:

1. **500 Node Simulation**: Registers 500 nodes and continuously updates their capacity every second
2. **High-Frequency Monitoring**: Simulates capacity monitoring at 50+ QPS (queries per second)
3. **Task Scheduling**: Simulates task assignment and management operations

## Test Scenarios

### 1. Node Simulation (`SDSNodeSimulator`)
- Registers nodes with unique hostnames and IP addresses
- Sends heartbeats every 1-2 seconds
- Updates capacity metrics with realistic variations
- Simulates CPU and memory usage changes
- Handles node deregistration on test completion

### 2. Capacity Monitoring (`SDSCapacityReader`)
- Lists all nodes at high frequency (targeting 50 QPS)
- Queries specific service types (coprocessor nodes)
- Discovers available services
- Finds nodes with available capacity
- Monitors cluster health

### 3. Task Scheduling (`SDSTaskScheduler`)
- Assigns tasks to available nodes
- Handles capacity conflicts gracefully
- Monitors cluster capacity
- Simulates realistic task workloads

## Quick Start

### Prerequisites

1. **SDS Backend Running**: Ensure the SDS backend is running and accessible
   ```bash
   docker-compose up -d sds-backend
   # or
   ./scripts/start-dev.sh
   ```

2. **Python 3.7+**: Required for running Locust
   ```bash
   python3 --version
   ```

### Option 1: Interactive Testing (Recommended)

Run the interactive load test with web UI:

```bash
./run-load-tests.sh interactive
```

Then open http://localhost:8089 in your browser to:
- Configure number of users (recommend 550 for full test)
- Set spawn rate (recommend 10-20 users/second)
- Monitor real-time statistics
- Start/stop tests as needed

### Option 2: Automated Testing

Run all test scenarios automatically:

```bash
./run-load-tests.sh all
```

Or run specific scenarios:

```bash
# 500 nodes simulation only
./run-load-tests.sh node-simulation

# High-frequency capacity monitoring
./run-load-tests.sh capacity-stress

# Combined high load test
./run-load-tests.sh high-load
```

### Option 3: Docker-based Testing

Run load tests in Docker containers:

```bash
# Start the load testing service
docker-compose -f docker-compose.yml -f docker-compose.loadtest.yml up sds-loadtest

# Access web UI at http://localhost:8089
```

## Configuration

### Load Test Parameters

The main configuration is in `locust.conf`:

```ini
host = http://localhost:8080
users = 550                 # Total simulated users
spawn-rate = 10            # Users spawned per second
run-time = 10m             # Test duration
```

### Scenario-Specific Configurations

- `scenarios/high-load.conf`: 600 users, 15-minute test
- `scenarios/capacity-stress.conf`: 100 users focused on capacity monitoring
- `scenarios/node-simulation.conf`: 500 users for node simulation only

### Environment Variables

- `SDS_HOST`: SDS backend URL (default: `http://localhost:8080`)

## Understanding the Results

### Key Metrics to Monitor

1. **Request Rate**: Should achieve ~50 QPS for capacity monitoring
2. **Response Times**: 
   - Node registration: < 100ms (95th percentile)
   - Capacity updates: < 50ms (95th percentile)
   - Node listing: < 200ms (95th percentile)
3. **Error Rate**: Should be < 1% under normal load
4. **Throughput**: Total requests per second across all operations

### Result Files

After running tests, check the `results/` directory for:

- `*.html`: Interactive HTML reports with charts and statistics
- `*_stats.csv`: Request statistics (response times, request rates, etc.)
- `*_failures.csv`: Failed request details
- `*_stats_history.csv`: Time-series statistics for trend analysis

### Sample Expected Performance

Under normal conditions with 550 concurrent users:

```
Name                          # Reqs    # Fails  Avg    Min    Max    Med    90%    95%    99%   RPS
register_node                   500       0      45     12     156    38     78     95     145   8.3
update_capacity               15000       0      23      8      89    19     35     42     67   250.0
send_heartbeat               12000       0      18      6      76    15     28     34     54   200.0
list_all_nodes                3000       0      67     15     234    52    125    156    201   50.0
list_coprocessor_nodes        2250       0      71     18     198    58    132    164    189   37.5
```

## Troubleshooting

### Common Issues

1. **Connection Refused**
   ```
   Solution: Ensure SDS backend is running on the specified host/port
   Check: curl http://localhost:8080/actuator/health
   ```

2. **High Error Rates**
   ```
   Possible causes:
   - Backend overloaded (reduce spawn rate)
   - Redis connection issues
   - Network latency
   ```

3. **Low QPS Achievement**
   ```
   Solutions:
   - Increase number of CapacityReader users
   - Reduce wait times in user classes
   - Check network bandwidth
   ```

### Debugging

Enable debug logging:

```bash
locust -f locustfile.py --host=http://localhost:8080 --loglevel=DEBUG
```

Monitor backend logs:

```bash
docker-compose logs -f sds-backend
```

## Advanced Usage

### Custom Test Scenarios

Modify `locustfile.py` to add custom test scenarios:

```python
class CustomTestUser(HttpUser):
    wait_time = between(1, 3)
    
    @task
    def custom_endpoint_test(self):
        self.client.get("/api/v1/custom-endpoint")
```

### Distributed Load Testing

Run load tests across multiple machines:

```bash
# On master machine
locust -f locustfile.py --master --host=http://your-sds-host:8080

# On worker machines
locust -f locustfile.py --worker --master-host=master-ip
```

### Performance Profiling

Add custom metrics and monitoring:

```python
import time
from locust import events

@events.request.add_listener
def my_request_handler(request_type, name, response_time, response_length, **kw):
    print(f"Request to {name} took {response_time}ms")
```

## Integration with CI/CD

### GitHub Actions Example

```yaml
name: Load Testing
on: [push, pull_request]

jobs:
  load-test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v2
      - name: Start SDS Backend
        run: docker-compose up -d sds-backend
      - name: Run Load Tests
        run: ./run-load-tests.sh high-load
      - name: Upload Results
        uses: actions/upload-artifact@v2
        with:
          name: load-test-results
          path: results/
```

## Best Practices

1. **Gradual Ramp-up**: Use appropriate spawn rates to avoid overwhelming the system
2. **Realistic Data**: Use varied hostnames, IPs, and capacity values
3. **Monitor Resources**: Watch CPU, memory, and network usage on both client and server
4. **Baseline Testing**: Establish performance baselines before making changes
5. **Regular Testing**: Run load tests regularly to catch performance regressions

## Support

For issues or questions about load testing:

1. Check the SDS backend logs for errors
2. Verify network connectivity between load test client and SDS backend
3. Review Locust documentation: https://docs.locust.io/
4. Monitor system resources during testing