#!/bin/bash

# Quick start script for SDS Load Testing
# This script provides a guided setup and execution

set -e

# Colors
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
RED='\033[0;31m'
NC='\033[0m'

echo -e "${BLUE}"
cat << "EOF"
   _____ _____   _____   _                    _   _______        _   
  / ____|  __ \ / ____| | |                  | | |__   __|      | |  
 | (___ | |  | | (___   | |     ___  __ _  __| |    | | ___  ___| |_ 
  \___ \| |  | |\___ \  | |    / _ \/ _` |/ _` |    | |/ _ \/ __| __|
  ____) | |__| |____) | | |___| (_) | (_| | (_| |    | |  __/\__ \ |_ 
 |_____/|_____/|_____/  |______\___/ \__,_|\__,_|    |_|\___||___/\__|
                                                                      
EOF
echo -e "${NC}"

echo -e "${BLUE}SDS Backend Load Testing - Quick Start${NC}"
echo -e "${BLUE}=====================================${NC}"
echo ""

# Check if SDS backend is running
echo -e "${YELLOW}🔍 Checking SDS Backend...${NC}"
if curl -s -f "http://localhost:8080/actuator/health" > /dev/null 2>&1; then
    echo -e "${GREEN}✅ SDS Backend is running${NC}"
else
    echo -e "${RED}❌ SDS Backend is not running${NC}"
    echo -e "${YELLOW}Starting SDS Backend...${NC}"
    
    if [ -f "docker-compose.yml" ]; then
        docker-compose up -d sds-backend
        echo -e "${YELLOW}Waiting for backend to be ready...${NC}"
        sleep 30
        
        if curl -s -f "http://localhost:8080/actuator/health" > /dev/null 2>&1; then
            echo -e "${GREEN}✅ SDS Backend is now running${NC}"
        else
            echo -e "${RED}❌ Failed to start SDS Backend${NC}"
            exit 1
        fi
    else
        echo -e "${RED}docker-compose.yml not found. Please start the SDS backend manually.${NC}"
        exit 1
    fi
fi

echo ""

# Install dependencies
echo -e "${YELLOW}📦 Installing dependencies...${NC}"
if command -v python3 &> /dev/null; then
    if ! python3 -c "import locust" &> /dev/null 2>&1; then
        pip3 install -r requirements.txt
    fi
    echo -e "${GREEN}✅ Dependencies ready${NC}"
else
    echo -e "${RED}❌ Python 3 is required${NC}"
    exit 1
fi

echo ""

# Show options
echo -e "${BLUE}🚀 Choose your load testing approach:${NC}"
echo ""
echo -e "${YELLOW}1. Interactive Web UI${NC} (Recommended for first-time users)"
echo -e "   • Visual interface at http://localhost:8089"
echo -e "   • Real-time charts and statistics"
echo -e "   • Full control over test parameters"
echo ""
echo -e "${YELLOW}2. Automated Full Test${NC} (Complete test suite)"
echo -e "   • Runs all scenarios automatically"
echo -e "   • Generates comprehensive reports"
echo -e "   • Takes ~30 minutes to complete"
echo ""
echo -e "${YELLOW}3. Quick Node Simulation${NC} (500 nodes only)"
echo -e "   • Tests node registration and capacity updates"
echo -e "   • Faster execution (~10 minutes)"
echo -e "   • Good for basic performance validation"
echo ""
echo -e "${YELLOW}4. Capacity Monitoring Test${NC} (50 QPS target)"
echo -e "   • Tests high-frequency capacity queries"
echo -e "   • Validates API performance under read load"
echo -e "   • Quick execution (~5 minutes)"
echo ""

read -p "Enter your choice (1-4): " choice

case $choice in
    1)
        echo -e "${GREEN}🎮 Starting Interactive Load Test...${NC}"
        echo -e "${YELLOW}Open http://localhost:8089 in your browser${NC}"
        echo -e "${YELLOW}Recommended settings:${NC}"
        echo -e "  • Users: 550 (500 nodes + 50 for monitoring)"
        echo -e "  • Spawn rate: 10-20 users/second"
        echo ""
        echo -e "${YELLOW}Press Ctrl+C to stop${NC}"
        ./run-load-tests.sh interactive
        ;;
    2)
        echo -e "${GREEN}🔄 Running Full Automated Test Suite...${NC}"
        ./run-load-tests.sh all
        ;;
    3)
        echo -e "${GREEN}⚡ Running Node Simulation Test...${NC}"
        ./run-load-tests.sh node-simulation
        ;;
    4)
        echo -e "${GREEN}📊 Running Capacity Monitoring Test...${NC}"
        ./run-load-tests.sh capacity-stress
        ;;
    *)
        echo -e "${RED}Invalid choice. Please run the script again.${NC}"
        exit 1
        ;;
esac

echo ""
echo -e "${GREEN}🎉 Load testing completed!${NC}"
echo -e "${YELLOW}📊 Check the 'results/' directory for detailed reports${NC}"
echo ""
echo -e "${BLUE}Next steps:${NC}"
echo -e "• Review HTML reports for detailed analysis"
echo -e "• Check CSV files for raw performance data"
echo -e "• Monitor SDS backend logs: ${YELLOW}docker-compose logs sds-backend${NC}"
echo -e "• Use monitor-test.py for real-time monitoring during tests"