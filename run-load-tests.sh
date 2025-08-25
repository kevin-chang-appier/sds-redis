#!/bin/bash

# SDS Backend Load Testing Script
# This script runs comprehensive load tests against the SDS backend API

set -e

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Configuration
SDS_HOST=${SDS_HOST:-"http://localhost:8080"}
RESULTS_DIR="results"
TIMESTAMP=$(date +"%Y%m%d_%H%M%S")

# Create results directory
mkdir -p "$RESULTS_DIR"

echo -e "${BLUE}🚀 SDS Backend Load Testing Suite${NC}"
echo -e "${BLUE}===================================${NC}"
echo ""
echo -e "Target Host: ${GREEN}$SDS_HOST${NC}"
echo -e "Results Directory: ${GREEN}$RESULTS_DIR${NC}"
echo -e "Timestamp: ${GREEN}$TIMESTAMP${NC}"
echo ""

# Function to check if SDS backend is running
check_sds_backend() {
    echo -e "${YELLOW}🔍 Checking SDS Backend availability...${NC}"
    
    if curl -s -f "$SDS_HOST/actuator/health" > /dev/null 2>&1; then
        echo -e "${GREEN}✅ SDS Backend is running and healthy${NC}"
        return 0
    else
        echo -e "${RED}❌ SDS Backend is not accessible at $SDS_HOST${NC}"
        echo -e "${YELLOW}💡 Make sure the SDS backend is running:${NC}"
        echo -e "   docker-compose up -d sds-backend"
        echo -e "   or"
        echo -e "   ./scripts/start-dev.sh"
        return 1
    fi
}

# Function to install Python dependencies
install_dependencies() {
    echo -e "${YELLOW}📦 Installing Python dependencies...${NC}"
    
    if command -v python3 &> /dev/null; then
        if ! python3 -c "import locust" &> /dev/null; then
            echo -e "${YELLOW}Installing locust and dependencies...${NC}"
            pip3 install -r requirements.txt
        else
            echo -e "${GREEN}✅ Dependencies already installed${NC}"
        fi
    else
        echo -e "${RED}❌ Python 3 is required but not installed${NC}"
        exit 1
    fi
}

# Function to run a specific test scenario
run_test_scenario() {
    local scenario_name=$1
    local config_file=$2
    local description=$3
    
    echo ""
    echo -e "${BLUE}🧪 Running $scenario_name${NC}"
    echo -e "${BLUE}$(printf '=%.0s' {1..50})${NC}"
    echo -e "Description: $description"
    echo ""
    
    # Update host in config file
    sed -i.bak "s|host = .*|host = $SDS_HOST|g" "$config_file"
    
    # Run the test
    locust -f locustfile.py --config="$config_file" \
        --csv="$RESULTS_DIR/${scenario_name}_${TIMESTAMP}" \
        --html="$RESULTS_DIR/${scenario_name}_${TIMESTAMP}.html"
    
    # Restore original config
    mv "$config_file.bak" "$config_file"
    
    echo -e "${GREEN}✅ $scenario_name completed${NC}"
}

# Function to run interactive test
run_interactive_test() {
    echo ""
    echo -e "${BLUE}🎮 Running Interactive Load Test${NC}"
    echo -e "${BLUE}$(printf '=%.0s' {1..35})${NC}"
    echo ""
    echo -e "${YELLOW}This will start the Locust web UI where you can:${NC}"
    echo -e "  • Configure the number of users (recommend 550 for full test)"
    echo -e "  • Set spawn rate (recommend 10-20 users/second)"
    echo -e "  • Monitor real-time statistics"
    echo -e "  • Start/stop tests as needed"
    echo ""
    echo -e "${YELLOW}Access the web UI at: ${GREEN}http://localhost:8089${NC}"
    echo ""
    echo -e "${YELLOW}Press Ctrl+C to stop the test${NC}"
    echo ""
    
    locust -f locustfile.py --host="$SDS_HOST" --web-port=8089
}

# Function to show usage
show_usage() {
    echo -e "${BLUE}Usage: $0 [OPTION]${NC}"
    echo ""
    echo -e "${YELLOW}Options:${NC}"
    echo -e "  all              Run all test scenarios"
    echo -e "  interactive      Run interactive test with web UI"
    echo -e "  high-load        Run high load test (500 nodes + 50 QPS)"
    echo -e "  capacity-stress  Run capacity monitoring stress test"
    echo -e "  node-simulation  Run node simulation only"
    echo -e "  help             Show this help message"
    echo ""
    echo -e "${YELLOW}Environment Variables:${NC}"
    echo -e "  SDS_HOST         SDS backend URL (default: http://localhost:8080)"
    echo ""
    echo -e "${YELLOW}Examples:${NC}"
    echo -e "  $0 interactive"
    echo -e "  $0 high-load"
    echo -e "  SDS_HOST=http://192.168.1.100:8080 $0 all"
}

# Main execution
main() {
    local command=${1:-"help"}
    
    case $command in
        "all")
            check_sds_backend || exit 1
            install_dependencies
            
            run_test_scenario "node-simulation" "scenarios/node-simulation.conf" \
                "500 nodes registering and updating capacity every second"
            
            run_test_scenario "capacity-stress" "scenarios/capacity-stress.conf" \
                "High-frequency capacity monitoring (50+ QPS)"
            
            run_test_scenario "high-load" "scenarios/high-load.conf" \
                "Combined load: 500 nodes + high QPS monitoring + task scheduling"
            
            echo ""
            echo -e "${GREEN}🎉 All load tests completed!${NC}"
            echo -e "${YELLOW}📊 Check the results in the '$RESULTS_DIR' directory${NC}"
            ;;
            
        "interactive")
            check_sds_backend || exit 1
            install_dependencies
            run_interactive_test
            ;;
            
        "high-load")
            check_sds_backend || exit 1
            install_dependencies
            run_test_scenario "high-load" "scenarios/high-load.conf" \
                "Combined load: 500 nodes + high QPS monitoring + task scheduling"
            ;;
            
        "capacity-stress")
            check_sds_backend || exit 1
            install_dependencies
            run_test_scenario "capacity-stress" "scenarios/capacity-stress.conf" \
                "High-frequency capacity monitoring (50+ QPS)"
            ;;
            
        "node-simulation")
            check_sds_backend || exit 1
            install_dependencies
            run_test_scenario "node-simulation" "scenarios/node-simulation.conf" \
                "500 nodes registering and updating capacity every second"
            ;;
            
        "help"|*)
            show_usage
            ;;
    esac
}

# Run main function with all arguments
main "$@"