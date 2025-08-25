# SDS Operations Runbook

This runbook provides step-by-step procedures for operating and maintaining the Service Discovery System (SDS) in production environments.

## Table of Contents

- [Daily Operations](#daily-operations)
- [Deployment Procedures](#deployment-procedures)
- [Backup and Recovery](#backup-and-recovery)
- [Scaling Operations](#scaling-operations)
- [Maintenance Procedures](#maintenance-procedures)
- [Incident Response](#incident-response)
- [Performance Tuning](#performance-tuning)
- [Security Operations](#security-operations)

## Daily Operations

### Morning Health Check

Perform these checks every morning to ensure system health:

#### 1. System Status Verification

```bash
#!/bin/bash
# daily-health-check.sh

echo "=== SDS Daily Health Check - $(date) ==="

# Check SDS Backend Health
echo "1. Checking SDS Backend..."
curl -f http://localhost:8080/actuator/health || echo "❌ SDS Backend unhealthy"

# Check Redis Health
echo "2. Checking Redis..."
redis-cli ping | grep -q "PONG" && echo "✅ Redis healthy" || echo "❌ Redis unhealthy"

# Check Node Count
echo "3. Checking registered nodes..."
NODE_COUNT=$(curl -s http://localhost:8080/api/v1/nodes | jq length)
echo "   Registered nodes: $NODE_COUNT"

# Check Cluster Capacity
echo "4. Checking cluster capacity..."
CAPACITY=$(curl -s http://localhost:8080/api/v1/discovery/health)
FREE_SLOTS=$(echo $CAPACITY | jq .freeSlots)
TOTAL_SLOTS=$(echo $CAPACITY | jq .totalSlots)
UTILIZATION=$(echo "scale=2; ($TOTAL_SLOTS - $FREE_SLOTS) * 100 / $TOTAL_SLOTS" | bc)
echo "   Capacity: $FREE_SLOTS/$TOTAL_SLOTS free (${UTILIZATION}% utilized)"

# Check for Inactive Nodes
echo "5. Checking for inactive nodes..."
INACTIVE_COUNT=$(curl -s http://localhost:8080/api/v1/nodes | jq '[.[] | select(.status == "INACTIVE")] | length')
echo "   Inactive nodes: $INACTIVE_COUNT"

# Check Recent Errors
echo "6. Checking recent errors..."
ERROR_COUNT=$(grep -c "ERROR" /var/log/sds/backend.log | tail -1000)
echo "   Recent errors (last 1000 lines): $ERROR_COUNT"

echo "=== Health Check Complete ==="
```

#### 2. Capacity Planning Review

```bash
#!/bin/bash
# capacity-review.sh

echo "=== Daily Capacity Review ==="

# Get capacity trends
curl -s http://localhost:8080/api/v1/discovery/health | jq '{
  totalNodes: .totalNodes,
  activeNodes: .activeNodes,
  totalSlots: .totalSlots,
  freeSlots: .freeSlots,
  utilization: .clusterUtilization
}'

# Check for nodes approaching capacity limits
curl -s http://localhost:8080/api/v1/nodes | jq '.[] | select(.capacityMetrics.freeSlots < 5) | {
  nodeId: .nodeId,
  hostname: .hostname,
  freeSlots: .capacityMetrics.freeSlots,
  totalSlots: .capacityMetrics.totalSlots
}'

# Generate capacity report
echo "Capacity recommendations:"
if [ "$UTILIZATION" -gt 80 ]; then
    echo "⚠️  High utilization detected. Consider adding more nodes."
elif [ "$UTILIZATION" -lt 20 ]; then
    echo "ℹ️  Low utilization. Consider scaling down if sustained."
else
    echo "✅ Capacity utilization is within normal range."
fi
```

### Log Rotation and Cleanup

```bash
#!/bin/bash
# log-cleanup.sh

# Rotate SDS logs
logrotate /etc/logrotate.d/sds

# Clean old Redis logs
find /var/log/redis -name "*.log" -mtime +7 -delete

# Archive old task assignment logs
find /var/log/sds/tasks -name "*.log" -mtime +30 -exec gzip {} \;

# Clean temporary files
find /tmp -name "sds-*" -mtime +1 -delete

echo "Log cleanup completed at $(date)"
```

## Deployment Procedures

### Rolling Deployment

#### 1. Pre-Deployment Checklist

```bash
#!/bin/bash
# pre-deployment-check.sh

echo "=== Pre-Deployment Checklist ==="

# Verify backup exists
if [ -f "/backup/redis-$(date +%Y%m%d).rdb" ]; then
    echo "✅ Recent Redis backup exists"
else
    echo "❌ No recent Redis backup found"
    exit 1
fi

# Check system resources
DISK_USAGE=$(df / | awk 'NR==2 {print $5}' | sed 's/%//')
if [ "$DISK_USAGE" -gt 80 ]; then
    echo "❌ Disk usage too high: ${DISK_USAGE}%"
    exit 1
fi

# Verify no critical alerts
CRITICAL_ALERTS=$(curl -s http://prometheus:9090/api/v1/alerts | jq '.data.alerts[] | select(.labels.severity == "critical") | length')
if [ "$CRITICAL_ALERTS" -gt 0 ]; then
    echo "❌ Critical alerts active: $CRITICAL_ALERTS"
    exit 1
fi

echo "✅ Pre-deployment checks passed"
```

#### 2. Backend Service Deployment

```bash
#!/bin/bash
# deploy-backend.sh

VERSION=$1
if [ -z "$VERSION" ]; then
    echo "Usage: $0 <version>"
    exit 1
fi

echo "Deploying SDS Backend version $VERSION"

# Pull new image
docker pull sds-backend:$VERSION

# Update docker-compose with new version
sed -i "s/sds-backend:.*/sds-backend:$VERSION/" docker-compose.yml

# Rolling update (if using multiple instances)
for instance in sds-backend-1 sds-backend-2 sds-backend-3; do
    echo "Updating $instance..."
    
    # Stop instance
    docker-compose stop $instance
    
    # Wait for health check to pass on other instances
    sleep 30
    
    # Start with new version
    docker-compose up -d $instance
    
    # Wait for health check
    for i in {1..30}; do
        if curl -f http://$instance:8080/actuator/health; then
            echo "✅ $instance healthy"
            break
        fi
        sleep 10
    done
done

echo "Deployment completed"
```

#### 3. Client Library Updates

```bash
#!/bin/bash
# update-clients.sh

# Graceful client updates
for client in coprocessor-1 coprocessor-2 coprocessor-3; do
    echo "Updating $client..."
    
    # Put node in maintenance mode
    NODE_ID=$(docker exec $client cat /tmp/node-id)
    curl -X PUT http://localhost:8080/api/v1/nodes/$NODE_ID/maintenance \
         -H "Content-Type: application/json" \
         -d '{"maintenanceMode": true, "reason": "Software update"}'
    
    # Wait for running tasks to complete
    sleep 60
    
    # Update client
    docker-compose stop $client
    docker-compose up -d $client
    
    # Remove from maintenance mode
    sleep 30
    curl -X PUT http://localhost:8080/api/v1/nodes/$NODE_ID/maintenance \
         -H "Content-Type: application/json" \
         -d '{"maintenanceMode": false, "reason": "Update completed"}'
done
```

### Rollback Procedures

```bash
#!/bin/bash
# rollback.sh

PREVIOUS_VERSION=$1
if [ -z "$PREVIOUS_VERSION" ]; then
    echo "Usage: $0 <previous-version>"
    exit 1
fi

echo "Rolling back to version $PREVIOUS_VERSION"

# Update docker-compose
sed -i "s/sds-backend:.*/sds-backend:$PREVIOUS_VERSION/" docker-compose.yml

# Restart services
docker-compose down
docker-compose up -d

# Verify rollback
sleep 30
if curl -f http://localhost:8080/actuator/health; then
    echo "✅ Rollback successful"
else
    echo "❌ Rollback failed"
    exit 1
fi
```

## Backup and Recovery

### Automated Backup

```bash
#!/bin/bash
# backup.sh - Run daily via cron

BACKUP_DIR="/backup/sds"
DATE=$(date +%Y%m%d_%H%M%S)

mkdir -p $BACKUP_DIR

echo "Starting backup at $(date)"

# Backup Redis data
redis-cli --rdb $BACKUP_DIR/redis_$DATE.rdb
echo "Redis backup completed"

# Backup configuration files
tar -czf $BACKUP_DIR/config_$DATE.tar.gz \
    /etc/sds/ \
    /opt/sds/config/ \
    docker-compose.yml
echo "Configuration backup completed"

# Backup application logs (last 7 days)
find /var/log/sds -name "*.log" -mtime -7 -exec tar -czf $BACKUP_DIR/logs_$DATE.tar.gz {} +
echo "Log backup completed"

# Clean old backups (keep 30 days)
find $BACKUP_DIR -name "*.rdb" -mtime +30 -delete
find $BACKUP_DIR -name "*.tar.gz" -mtime +30 -delete

echo "Backup completed at $(date)"
```

### Recovery Procedures

#### 1. Redis Data Recovery

```bash
#!/bin/bash
# recover-redis.sh

BACKUP_FILE=$1
if [ -z "$BACKUP_FILE" ]; then
    echo "Usage: $0 <backup-file>"
    exit 1
fi

echo "Recovering Redis from $BACKUP_FILE"

# Stop Redis
systemctl stop redis

# Backup current data
cp /var/lib/redis/dump.rdb /var/lib/redis/dump.rdb.backup

# Restore from backup
cp $BACKUP_FILE /var/lib/redis/dump.rdb
chown redis:redis /var/lib/redis/dump.rdb

# Start Redis
systemctl start redis

# Verify recovery
sleep 10
if redis-cli ping | grep -q "PONG"; then
    echo "✅ Redis recovery successful"
    redis-cli dbsize
else
    echo "❌ Redis recovery failed"
    exit 1
fi
```

#### 2. Full System Recovery

```bash
#!/bin/bash
# full-recovery.sh

echo "Starting full system recovery"

# Stop all services
docker-compose down
systemctl stop redis

# Restore Redis
./recover-redis.sh /backup/sds/redis_latest.rdb

# Restore configuration
tar -xzf /backup/sds/config_latest.tar.gz -C /

# Start services
systemctl start redis
sleep 10
docker-compose up -d

# Verify recovery
sleep 60
./daily-health-check.sh

echo "Full recovery completed"
```

## Scaling Operations

### Horizontal Scaling

#### 1. Add SDS Backend Instance

```bash
#!/bin/bash
# add-backend-instance.sh

INSTANCE_NAME=$1
if [ -z "$INSTANCE_NAME" ]; then
    echo "Usage: $0 <instance-name>"
    exit 1
fi

# Add to docker-compose
cat >> docker-compose.yml << EOF

  $INSTANCE_NAME:
    image: sds-backend:latest
    ports:
      - "808X:8080"  # Replace X with next available port
    environment:
      - REDIS_URL=redis://redis:6379
      - INSTANCE_ID=$INSTANCE_NAME
    depends_on:
      - redis
EOF

# Start new instance
docker-compose up -d $INSTANCE_NAME

# Update load balancer configuration
# (Implementation depends on your load balancer)

echo "Backend instance $INSTANCE_NAME added"
```

#### 2. Add Coprocessor Nodes

```bash
#!/bin/bash
# add-coprocessor.sh

NODE_COUNT=$1
TOTAL_SLOTS=${2:-40}

if [ -z "$NODE_COUNT" ]; then
    echo "Usage: $0 <node-count> [total-slots]"
    exit 1
fi

for i in $(seq 1 $NODE_COUNT); do
    INSTANCE_NAME="coprocessor-new-$i"
    
    # Add to docker-compose
    cat >> docker-compose.yml << EOF

  $INSTANCE_NAME:
    image: coprocessor-sim:latest
    environment:
      - SDS_URL=http://sds-backend:8080
      - TOTAL_SLOTS=$TOTAL_SLOTS
      - NODE_ID=$INSTANCE_NAME
    depends_on:
      - sds-backend
EOF

    # Start instance
    docker-compose up -d $INSTANCE_NAME
    
    echo "Started coprocessor instance: $INSTANCE_NAME"
    sleep 5
done

echo "Added $NODE_COUNT coprocessor nodes"
```

### Vertical Scaling

#### 1. Increase Backend Resources

```yaml
# docker-compose.yml
services:
  sds-backend:
    image: sds-backend:latest
    deploy:
      resources:
        limits:
          cpus: '2.0'      # Increased from 1.0
          memory: 4G       # Increased from 2G
        reservations:
          cpus: '1.0'
          memory: 2G
```

#### 2. Redis Memory Scaling

```bash
#!/bin/bash
# scale-redis-memory.sh

NEW_MEMORY=$1  # e.g., 4gb
if [ -z "$NEW_MEMORY" ]; then
    echo "Usage: $0 <new-memory-limit>"
    exit 1
fi

# Update Redis configuration
redis-cli config set maxmemory $NEW_MEMORY
redis-cli config rewrite

echo "Redis memory limit updated to $NEW_MEMORY"
```

## Maintenance Procedures

### Scheduled Maintenance

#### 1. Weekly Maintenance Window

```bash
#!/bin/bash
# weekly-maintenance.sh

echo "Starting weekly maintenance at $(date)"

# Put all nodes in maintenance mode
curl -s http://localhost:8080/api/v1/nodes | jq -r '.[].nodeId' | while read nodeId; do
    curl -X PUT http://localhost:8080/api/v1/nodes/$nodeId/maintenance \
         -H "Content-Type: application/json" \
         -d '{"maintenanceMode": true, "reason": "Weekly maintenance"}'
done

# Wait for running tasks to complete
echo "Waiting for tasks to complete..."
sleep 300

# Perform maintenance tasks
echo "Performing maintenance tasks..."

# Update system packages
apt update && apt upgrade -y

# Clean Docker images
docker system prune -f

# Optimize Redis
redis-cli debug restart

# Restart services
docker-compose restart

# Remove maintenance mode
sleep 60
curl -s http://localhost:8080/api/v1/nodes | jq -r '.[].nodeId' | while read nodeId; do
    curl -X PUT http://localhost:8080/api/v1/nodes/$nodeId/maintenance \
         -H "Content-Type: application/json" \
         -d '{"maintenanceMode": false, "reason": "Maintenance completed"}'
done

echo "Weekly maintenance completed at $(date)"
```

#### 2. Redis Maintenance

```bash
#!/bin/bash
# redis-maintenance.sh

echo "Starting Redis maintenance"

# Create backup before maintenance
redis-cli --rdb /backup/redis-maintenance-$(date +%Y%m%d).rdb

# Analyze memory usage
redis-cli --bigkeys > /tmp/redis-bigkeys.txt

# Clean expired keys
redis-cli eval "return redis.call('del', unpack(redis.call('keys', ARGV[1])))" 0 "expired:*"

# Defragment if needed
FRAGMENTATION=$(redis-cli info memory | grep mem_fragmentation_ratio | cut -d: -f2)
if (( $(echo "$FRAGMENTATION > 1.5" | bc -l) )); then
    echo "High fragmentation detected: $FRAGMENTATION"
    redis-cli memory doctor
fi

echo "Redis maintenance completed"
```

### Certificate Management

```bash
#!/bin/bash
# cert-renewal.sh

# Renew SSL certificates (if using HTTPS)
certbot renew --quiet

# Update nginx configuration if certificates renewed
if [ $? -eq 0 ]; then
    nginx -t && systemctl reload nginx
    echo "Certificates renewed and nginx reloaded"
fi

# Check certificate expiration
openssl x509 -in /etc/ssl/certs/sds.crt -noout -dates
```

## Incident Response

### Critical Service Down

#### 1. Immediate Response

```bash
#!/bin/bash
# incident-response.sh

echo "=== INCIDENT RESPONSE ACTIVATED ==="
echo "Time: $(date)"

# Check service status
systemctl status sds-backend redis

# Check Docker containers
docker-compose ps

# Check system resources
df -h
free -m
top -bn1 | head -20

# Check network connectivity
ping -c 3 8.8.8.8

# Collect logs
mkdir -p /tmp/incident-$(date +%Y%m%d_%H%M%S)
cp /var/log/sds/*.log /tmp/incident-*/
docker-compose logs > /tmp/incident-*/docker-logs.txt

echo "Initial diagnostics completed"
```

#### 2. Service Recovery

```bash
#!/bin/bash
# service-recovery.sh

SERVICE=$1
if [ -z "$SERVICE" ]; then
    echo "Usage: $0 <service-name>"
    exit 1
fi

case $SERVICE in
    "sds-backend")
        echo "Recovering SDS Backend..."
        docker-compose restart sds-backend
        sleep 30
        curl -f http://localhost:8080/actuator/health
        ;;
    "redis")
        echo "Recovering Redis..."
        systemctl restart redis
        sleep 10
        redis-cli ping
        ;;
    "all")
        echo "Recovering all services..."
        docker-compose down
        systemctl restart redis
        sleep 10
        docker-compose up -d
        sleep 60
        ./daily-health-check.sh
        ;;
esac
```

### Data Corruption Response

```bash
#!/bin/bash
# data-corruption-response.sh

echo "=== DATA CORRUPTION DETECTED ==="

# Immediate isolation
docker-compose stop sds-backend

# Backup current state
redis-cli --rdb /backup/corrupted-state-$(date +%Y%m%d_%H%M%S).rdb

# Analyze corruption
redis-cli debug object nodes:coprocessor:* > /tmp/corruption-analysis.txt

# Restore from last known good backup
LATEST_BACKUP=$(ls -t /backup/redis_*.rdb | head -1)
./recover-redis.sh $LATEST_BACKUP

# Restart services
docker-compose up -d

# Verify recovery
sleep 60
./daily-health-check.sh

echo "Data corruption response completed"
```

## Performance Tuning

### JVM Tuning

```bash
#!/bin/bash
# jvm-tuning.sh

# Calculate optimal heap size (50-75% of available memory)
TOTAL_MEM=$(free -m | awk 'NR==2{printf "%.0f", $2}')
HEAP_SIZE=$((TOTAL_MEM * 60 / 100))

# Update JVM options
cat > /opt/sds/jvm-options.txt << EOF
-Xms${HEAP_SIZE}m
-Xmx${HEAP_SIZE}m
-XX:+UseG1GC
-XX:MaxGCPauseMillis=200
-XX:+UseStringDeduplication
-XX:+OptimizeStringConcat
-Djava.awt.headless=true
-Dfile.encoding=UTF-8
EOF

echo "JVM tuning completed. Heap size: ${HEAP_SIZE}MB"
```

### Redis Tuning

```bash
#!/bin/bash
# redis-tuning.sh

# Optimize Redis configuration
redis-cli config set maxmemory-policy allkeys-lru
redis-cli config set tcp-keepalive 60
redis-cli config set timeout 300
redis-cli config set tcp-backlog 511

# Save configuration
redis-cli config rewrite

echo "Redis tuning completed"
```

### Network Tuning

```bash
#!/bin/bash
# network-tuning.sh

# Optimize TCP settings for high throughput
echo 'net.core.rmem_max = 16777216' >> /etc/sysctl.conf
echo 'net.core.wmem_max = 16777216' >> /etc/sysctl.conf
echo 'net.ipv4.tcp_rmem = 4096 87380 16777216' >> /etc/sysctl.conf
echo 'net.ipv4.tcp_wmem = 4096 65536 16777216' >> /etc/sysctl.conf
echo 'net.core.netdev_max_backlog = 5000' >> /etc/sysctl.conf

# Apply settings
sysctl -p

echo "Network tuning completed"
```

## Security Operations

### Security Audit

```bash
#!/bin/bash
# security-audit.sh

echo "=== Security Audit ==="

# Check for unauthorized access attempts
grep "401\|403" /var/log/nginx/access.log | tail -20

# Verify SSL certificate
openssl s509 -in /etc/ssl/certs/sds.crt -text -noout

# Check for suspicious Redis commands
redis-cli monitor | grep -E "(FLUSHDB|FLUSHALL|CONFIG|DEBUG)" &
MONITOR_PID=$!
sleep 60
kill $MONITOR_PID

# Audit user access
last | head -20

# Check file permissions
find /opt/sds -type f -perm /o+w -ls

echo "Security audit completed"
```

### Access Control Update

```bash
#!/bin/bash
# update-access-control.sh

# Update Redis password
NEW_PASSWORD=$(openssl rand -base64 32)
redis-cli config set requirepass $NEW_PASSWORD
redis-cli config rewrite

# Update application configuration
sed -i "s/redis-password=.*/redis-password=$NEW_PASSWORD/" /opt/sds/config/application.properties

# Restart services to apply new password
docker-compose restart

echo "Access control updated"
```

This operations runbook provides comprehensive procedures for managing SDS in production. Regular execution of these procedures ensures system reliability, performance, and security.