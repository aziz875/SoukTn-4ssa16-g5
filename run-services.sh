#!/bin/bash
# SoukTn - start the backend locally, in dependency order.
#
# Requirements: Java 21, MySQL running on DB_HOST:DB_PORT, jars built with
#   mvn -f Backend/pom.xml clean package -DskipTests
# Usage:  DB_PASSWORD=<your MySQL password> ./run-services.sh
# Stop:   Ctrl+C (stops every service started by this script)

set -e

: "${DB_PASSWORD:?Set DB_PASSWORD to your MySQL password, for example: DB_PASSWORD=... ./run-services.sh}"

DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-3306}"
DB_USER="${DB_USER:-root}"
BACKEND_DIR="$(cd "$(dirname "$0")" && pwd)/Backend"
LOG_DIR="${LOG_DIR:-$HOME/souktn-logs}"
mkdir -p "$LOG_DIR"

PIDS=()

start() {
  local name="$1" port="$2"; shift 2
  echo "> $name (port $port)"
  java -jar "$@" > "$LOG_DIR/$name.log" 2>&1 &
  PIDS+=("$!")
  for _ in $(seq 1 60); do
    (echo > "/dev/tcp/127.0.0.1/$port") 2>/dev/null && { echo "  up"; return; }
    sleep 2
  done
  echo "  not up after 120 s, see $LOG_DIR/$name.log" >&2
  exit 1
}

cleanup() {
  echo "Stopping services..."
  kill "${PIDS[@]}" 2>/dev/null || true
  exit 0
}
trap cleanup INT TERM

cd "$BACKEND_DIR"

# 1. Discovery: two Eureka peers
start discovery-8761 8761 discovery-server/target/discovery-server-1.0.0-SNAPSHOT.jar --SERVER_PORT=8761 --EUREKA_PEER_URI=http://localhost:8762/eureka/
start discovery-8762 8762 discovery-server/target/discovery-server-1.0.0-SNAPSHOT.jar --SERVER_PORT=8762 --EUREKA_PEER_URI=http://localhost:8761/eureka/

# 2. Config server (serves Backend/config-repo)
start config-server 8888 config-server/target/config-server-1.0.0-SNAPSHOT.jar --SERVER_PORT=8888

# 3. API gateway
start api-gateway 8080 api-gateway/target/api-gateway-1.0.0-SNAPSHOT.jar --SERVER_PORT=8080

# 4. Business services
start delivery-service 8085 delivery-service/target/delivery-service-1.0.0-SNAPSHOT.jar \
  --DB_HOST="$DB_HOST" --DB_PORT="$DB_PORT" --DB_NAME=delivery_db --DB_USER="$DB_USER" --DB_PASSWORD="$DB_PASSWORD" \
  --SERVER_PORT=8085

start payment-service 8084 payment-service/target/payment-service-1.0.0-SNAPSHOT.jar \
  --DB_HOST="$DB_HOST" --DB_PORT="$DB_PORT" --DB_NAME=payment_db --DB_USER="$DB_USER" --DB_PASSWORD="$DB_PASSWORD" \
  --SERVER_PORT=8084

start payment-service-2 9084 payment-service/target/payment-service-1.0.0-SNAPSHOT.jar \
  --DB_HOST="$DB_HOST" --DB_PORT="$DB_PORT" --DB_NAME=payment_db --DB_USER="$DB_USER" --DB_PASSWORD="$DB_PASSWORD" \
  --SERVER_PORT=9084

echo ""
echo "All services are up. Logs: $LOG_DIR"
echo "  Eureka dashboard : http://localhost:8761  (peer 8762)"
echo "  Config server    : http://localhost:8888/payment/default"
echo "  API gateway      : http://localhost:8080  (health: /actuator/health)"
echo "  Payment direct   : http://localhost:8084/swagger-ui.html and http://localhost:9084/swagger-ui.html"
echo "  Delivery direct  : http://localhost:8085/swagger-ui.html"
echo ""
echo "Press Ctrl+C to stop."
wait
