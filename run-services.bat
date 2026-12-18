@echo off
REM SoukTn - start the backend locally on Windows, in dependency order.
REM
REM Requirements: Java 21, MySQL running on DB_HOST:DB_PORT, jars built with
REM   mvn -f Backend\pom.xml clean package -DskipTests
REM Usage (in cmd):  set DB_PASSWORD=your_mysql_password
REM                  run-services.bat
REM Stop: close the service windows, or run stop-services from Task Manager.

if "%DB_PASSWORD%"=="" (
  echo Set DB_PASSWORD first, for example: set DB_PASSWORD=your_mysql_password
  exit /b 1
)

if "%DB_HOST%"=="" set DB_HOST=localhost
if "%DB_PORT%"=="" set DB_PORT=3306
if "%DB_USER%"=="" set DB_USER=root

set BACKEND_DIR=%~dp0Backend
set LOG_DIR=%USERPROFILE%\souktn-logs
if not exist "%LOG_DIR%" mkdir "%LOG_DIR%"

cd /d "%BACKEND_DIR%"

echo Starting Eureka discovery server (8761)...
set SERVER_PORT=8761
start "discovery-8761" /min cmd /c java -jar discovery-server\target\discovery-server-1.0.0-SNAPSHOT.jar ^> "%LOG_DIR%\discovery-8761.log" 2^>^&1
timeout /t 10 /nobreak > nul

echo Starting config server (8888)...
set SERVER_PORT=8888
start "config-server" /min cmd /c java -jar config-server\target\config-server-1.0.0-SNAPSHOT.jar ^> "%LOG_DIR%\config-server.log" 2^>^&1
timeout /t 10 /nobreak > nul

echo Starting API gateway (8080)...
set SERVER_PORT=8080
start "api-gateway" /min cmd /c java -jar api-gateway\target\api-gateway-1.0.0-SNAPSHOT.jar ^> "%LOG_DIR%\api-gateway.log" 2^>^&1
timeout /t 10 /nobreak > nul

echo Starting order service (8083)...
set SERVER_PORT=8083
start "order-service" /min cmd /c java -jar OrderService\target\order-service-1.0.0-SNAPSHOT.jar --DB_HOST=%DB_HOST% --DB_PORT=%DB_PORT% --DB_NAME=order_db --DB_USER=%DB_USER% --DB_PASSWORD=%DB_PASSWORD% ^> "%LOG_DIR%\order-service.log" 2^>^&1
timeout /t 10 /nobreak > nul

echo Starting delivery service (8085)...
set SERVER_PORT=8085
start "delivery-service" /min cmd /c java -jar delivery-service\target\delivery-service-1.0.0-SNAPSHOT.jar --DB_HOST=%DB_HOST% --DB_PORT=%DB_PORT% --DB_NAME=delivery_db --DB_USER=%DB_USER% --DB_PASSWORD=%DB_PASSWORD% ^> "%LOG_DIR%\delivery-service.log" 2^>^&1
timeout /t 10 /nobreak > nul

echo Starting dispute service (8086)...
set SERVER_PORT=8086
start "dispute-service" /min cmd /c java -jar dispute-service\target\dispute-service-1.0.0-SNAPSHOT.jar --DB_HOST=%DB_HOST% --DB_PORT=%DB_PORT% --DB_NAME=dispute_db --DB_USER=%DB_USER% --DB_PASSWORD=%DB_PASSWORD% ^> "%LOG_DIR%\dispute-service.log" 2^>^&1
timeout /t 10 /nobreak > nul

echo Starting payment service (8084)...
set SERVER_PORT=8084
start "payment-service" /min cmd /c java -jar payment-service\target\payment-service-1.0.0-SNAPSHOT.jar --DB_HOST=%DB_HOST% --DB_PORT=%DB_PORT% --DB_NAME=payment_db --DB_USER=%DB_USER% --DB_PASSWORD=%DB_PASSWORD% ^> "%LOG_DIR%\payment-service.log" 2^>^&1
timeout /t 10 /nobreak > nul

echo Starting payment service instance 2 (9084)...
set SERVER_PORT=9084
start "payment-service-2" /min cmd /c java -jar payment-service\target\payment-service-1.0.0-SNAPSHOT.jar --DB_HOST=%DB_HOST% --DB_PORT=%DB_PORT% --DB_NAME=payment_db --DB_USER=%DB_USER% --DB_PASSWORD=%DB_PASSWORD% ^> "%LOG_DIR%\payment-service-2.log" 2^>^&1

echo Starting notification service (8087)...
set SERVER_PORT=8087
start "notification-service" /min cmd /c java -jar notification-service\target\notification-service-1.0.0-SNAPSHOT.jar --DB_HOST=%DB_HOST% --DB_PORT=%DB_PORT% --DB_NAME=notification_db --DB_USER=%DB_USER% --DB_PASSWORD=%DB_PASSWORD% ^> "%LOG_DIR%\notification-service.log" 2^>^&1

echo.
echo All services started. Logs: %LOG_DIR%
echo   Eureka dashboard : http://localhost:8761
echo   Config server    : http://localhost:8888/payment/default
echo   API gateway      : http://localhost:8080  (health: /actuator/health)
echo   Payment direct   : http://localhost:8084/swagger-ui.html and http://localhost:9084/swagger-ui.html
echo   Order direct     : http://localhost:8083/swagger-ui.html
echo   Delivery direct  : http://localhost:8085/swagger-ui.html
echo   Dispute direct   : http://localhost:8086/swagger-ui.html
echo   Notification direct: http://localhost:8087/swagger-ui.html
echo.
