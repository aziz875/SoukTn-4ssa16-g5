# SoukTn Microservices - Configuration & Access Points

## 🏗️ Architecture Overview
- **API Gateway** (Port 8080): Single entry point with round-robin load balancing
- **Config Server** (Port 8888): Centralized configuration management
- **Discovery Server** (Port 8761): Eureka service registry with health checks
- **Microservices**: Auto-discovered via Eureka & load-balanced through API Gateway

---

## 📡 Port Allocation & Services

| Service | Port | Service Name (Eureka) | Via Gateway | Status |
|---------|------|----------------------|-------------|--------|
| Discovery Server | 8761 | discovery-server | N/A | ✅ Running |
| Config Server | 8888 | config-server | N/A | ✅ Running |
| API Gateway | 8080 | api-gateway | N/A | ✅ Running |
| Payment Service | 8084 | payment | `/api/payments/**` | ✅ Exists |
| Payment Service (instance 2) | 9084 | payment | `/api/payments/**` | ✅ Running (same `payment_db`; gateway round-robins between both) |
| Delivery Service | 8085 | delivery | `/api/deliveries/**` | ✅ Exists |
| Catalog Service | 8082 | catalog | `/api/catalog/**` | ⏳ To be created |
| Order Service | 8083 | order | `/api/orders/**` | ⏳ To be created |
| User Service | 8081 | user | `/api/users/**` | ⏳ To be created |
| Notification Service | 8087 | notification | `/api/notifications/**` | ⏳ To be created |
| Dispute Service | 8086 | dispute | `/api/disputes/**` | ⏳ To be created |

---

## 🌐 Access URLs

### Gateway & Discovery
```
API Gateway Main:          http://localhost:8080
API Gateway Swagger UI:    http://localhost:8080/swagger-ui.html
API Gateway Actuator:      http://localhost:8080/actuator
API Gateway Health:        http://localhost:8080/actuator/health

Eureka Dashboard:          http://localhost:8761
Eureka Services:           http://localhost:8761/eureka/apps/
Eureka Health:             http://localhost:8761/actuator/health

Config Server:             http://localhost:8888
Config Server Health:      http://localhost:8888/actuator/health
```

### Payment Service (via API Gateway)
```
Direct Access:             http://localhost:8084
Direct Swagger:            http://localhost:8084/swagger-ui.html
Direct Actuator:           http://localhost:8084/actuator
Direct Health:             http://localhost:8084/actuator/health

Via Gateway:               http://localhost:8080/api/payments
Via Gateway (Swagger):     http://localhost:8080/swagger-ui.html?urls.primaryName=Payment
Via Gateway (API Docs):    http://localhost:8080/api/payments/v3/api-docs
```

### Delivery Service (via API Gateway)
```
Direct Access:             http://localhost:8085
Direct Swagger:            http://localhost:8085/swagger-ui.html
Direct Actuator:           http://localhost:8085/actuator
Direct Health:             http://localhost:8085/actuator/health

Via Gateway:               http://localhost:8080/api/deliveries
Via Gateway (Swagger):     http://localhost:8080/swagger-ui.html?urls.primaryName=Delivery
Via Gateway (API Docs):    http://localhost:8080/api/deliveries/v3/api-docs
```

---

## 🔄 Load Balancing Configuration

### API Gateway Routes (YAML)

**Location**: `Backend/api-gateway/src/main/resources/application.yml`

Routes are declared in the gateway's YAML, not in Java code. The key is `spring.cloud.gateway.server.webflux.routes`, which is the key used by the Spring Cloud 2026.0.0 release train (the old `spring.cloud.gateway.routes` key is ignored):

```yaml
spring:
  cloud:
    gateway:
      server:
        webflux:
          routes:
            - id: payment
              uri: lb://PAYMENT
              predicates:
                - Path=/api/payments/**
            - id: delivery
              uri: lb://DELIVERY
              predicates:
                - Path=/api/deliveries/**
            - id: catalog
              uri: lb://CATALOG
              predicates:
                - Path=/api/catalog/**
            - id: order
              uri: lb://ORDER
              predicates:
                - Path=/api/orders/**
            - id: user
              uri: lb://USER
              predicates:
                - Path=/api/users/**
            - id: notification-service
              uri: lb://NOTIFICATION
              predicates:
                - Path=/api/notifications,/api/notifications/**,/api/reviews,/api/reviews/**
            - id: dispute
              uri: lb://DISPUTE
              predicates:
                - Path=/api/disputes/**
```

**How It Works**:
1. **Route Matching**: Each route matches a path pattern (`/api/{service}/**`)
3. **Load Balancer Prefix**: `lb://` prefix enables automatic load balancing
4. **Service Lookup**: Service names (payment, delivery, etc.) resolved via Eureka
5. **Request Distribution**: Requests distributed across all healthy instances

### Round-Robin Load Balancer
- **Type**: Spring Cloud Load Balancer (Round-Robin)
- **Configuration Location**: `Backend/api-gateway/src/main/resources/application.yml`
- **Retry Policy**: 3 retries on `SERVICE_UNAVAILABLE` or `BAD_GATEWAY`, for `GET` requests only. Retrying a `POST` (for example, creating a payment) could create it twice.
- **Cache TTL**: 35 seconds for service discovery
- **Ribbon**: Disabled (using modern Spring Cloud Load Balancer)

```yaml
spring.cloud.loadbalancer:
  ribbon.enabled: false           # Disabled old Ribbon LB
  round-robin.enabled: true       # Round-Robin enabled
  cache.ttl: 35s                  # Service cache validity

# Retry on failures (GET only)
spring.cloud.gateway.server.webflux.default-filters:
  - name: Retry
    args:
      retries: 3
      statuses: SERVICE_UNAVAILABLE,BAD_GATEWAY
      methods: GET
```

**Round-Robin Distribution**:
- Request 1 → Instance 1
- Request 2 → Instance 2
- Request 3 → Instance 3
- Request 4 → Instance 1 (cycles back)

### Gateway Routing (Load Balanced)
Each route uses `lb://<service-name>` for automatic load balancing:
- `lb://payment` → Payment Service(s) on 8084
- `lb://delivery` → Delivery Service(s) on 8085
- `lb://catalog` → Catalog Service(s) on 8082
- `lb://order` → Order Service(s) on 8083
- `lb://user` → User Service(s) on 8081
- `lb://NOTIFICATION` → Notification Service(s) on 8087 (serves `/api/notifications/**` and `/api/reviews/**`)
- `lb://dispute` → Dispute Service(s) on 8086

**Request Flow Example**:
```
Request: http://localhost:8080/api/payments/list
   ↓
Gateway matches: Path=/api/payments/**
   ↓
Routes to: lb://PAYMENT (YAML route in application.yml)
   ↓
Load Balancer resolves "payment" in Eureka
   ↓
Finds all payment service instances
   ↓
Round-Robin picks next instance in rotation
   ↓
Forwards request to selected instance (e.g., 8084)
   ↓
Response flows back through gateway
   ↓
Returns to client: JSON response
```

---

## 📋 Configuration Files

### Central Config Locations
- **API Gateway Config**: `Backend/api-gateway/src/main/resources/application.yml`
- **Service Configs**: `Backend/config-repo/<service-name>.yml`
- **Shared Config**: `Backend/config-repo/application.yml`

### Service Configuration Details

**Payment Service** (`Backend/config-repo/payment.yml`)
```yaml
server.port: 8084
springdoc.swagger-ui.path: /swagger-ui.html
springdoc.api-docs.path: /v3/api-docs
```

**Delivery Service** (`Backend/config-repo/delivery.yml`)
```yaml
server.port: 8085
springdoc.swagger-ui.path: /swagger-ui.html
springdoc.api-docs.path: /v3/api-docs
```

**All Other Services** (`Backend/config-repo/{catalog,order,user,notification,dispute}.yml`)
```yaml
server.port: {8082,8083,8081,8087,8086}
springdoc.swagger-ui.path: /swagger-ui.html
springdoc.api-docs.path: /v3/api-docs
```

---

## 🔍 Actuator Endpoints (Observability)

### Exposed Endpoints (All Services)
The shared config (`config-repo/application.yml`) exposes only these to every service:
```
/actuator/health          → Service health status (details when authorized)
/actuator/info            → Application info (version, team)
```

The following endpoints are NOT exposed by default. They expose sensitive configuration, so a service that needs one must enable it in its own config file, and never on the public gateway:
```
/actuator/metrics         → Performance metrics
/actuator/env             → Environment variables
/actuator/beans           → Spring beans
/actuator/mappings        → HTTP request mappings
/actuator/configprops     → Configuration properties
/actuator/loggers         → Logger management
```

### Quick Health Check Commands
```bash
# API Gateway
curl http://localhost:8080/actuator/health

# Discovery Server
curl http://localhost:8761/actuator/health

# Config Server
curl http://localhost:8888/actuator/health

# Payment Service
curl http://localhost:8084/actuator/health

# Delivery Service
curl http://localhost:8085/actuator/health
```

---

## 🚀 Starting Services

### Quick Start
```bash
./run-services.sh
```

This script will:
1. Start Discovery Server (8761)
2. Start Config Server (8888)
3. Start API Gateway (8080)
4. Start Payment Service (8084)
5. Start Delivery Service (8085)
6. Display all access URLs

### Individual Service Startup
```bash
# Payment Service
java -jar Backend/payment-service/target/payment-service-1.0.0-SNAPSHOT.jar \
  --SERVER_PORT=8084 \
  --EUREKA_URI=http://localhost:8761/eureka \
  --SPRING_CONFIG_IMPORT=http://localhost:8888

# Delivery Service
java -jar Backend/delivery-service/target/delivery-service-1.0.0-SNAPSHOT.jar \
  --SERVER_PORT=8085 \
  --EUREKA_URI=http://localhost:8761/eureka \
  --SPRING_CONFIG_IMPORT=http://localhost:8888
```

---

## ✅ Verification Checklist

- [x] Port allocation aligned with the architecture diagram: gateway 8080, user 8080
- [x] Round-robin load balancer configured in API Gateway
- [x] All services have Swagger UI endpoints
- [x] All services expose Actuator endpoints
- [x] Gateway routes configured for all 7 services
- [x] Service names match Eureka registration names
- [x] retry policy configured (3 retries)
- [x] Cache TTL set for load balancer (35s)
- [x] run-services.sh updated with all access URLs

---

## 🧪 Testing

### Test Gateway Routing
```bash
# Test Payment API through gateway (unversioned paths)
curl http://localhost:8080/api/payments

# Test Delivery API through gateway
curl http://localhost:8080/api/deliveries
```

### Test Load Balancing
```bash
# Check if payment service is registered in Eureka
curl http://localhost:8761/eureka/apps/payment | grep -i "instanceid"

# Check all registered services
curl http://localhost:8761/eureka/apps/ | grep -E '<name|<port'
```

### Test Actuator Endpoints
```bash
# Health and info are the only actuator endpoints exposed on the public gateway
curl http://localhost:8080/actuator/health | jq .
curl http://localhost:8080/actuator/info | jq .

# Metrics, env and configprops are NOT exposed through the gateway.
# Query them on the service directly (for example, payment on 8084):
curl http://localhost:8084/actuator/metrics | jq .
curl http://localhost:8084/actuator/configprops | jq .
```

---

## 📝 Notes

- **Service Discovery**: Services auto-register with Eureka on startup
- **Configuration Priority**: Service-specific config overrides common config
- **Load Balancing**: Round-robin distributes requests across multiple instances
- **Health Checks**: Eureka performs health checks every 30 seconds
- **API Documentation**: Swagger UI aggregates all service APIs through the gateway
