package tn.souktn.apigateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import tn.souktn.loadbalancer.NotificationRandomLoadBalancerConfiguration;

// Routes are defined in src/main/resources/application.yml (spring.cloud.gateway.routes).
// NOTIFICATION uses a random load balancer (owned by the notification service team).
@SpringBootApplication
@EnableDiscoveryClient
@LoadBalancerClient(
        name = "NOTIFICATION",
        configuration = NotificationRandomLoadBalancerConfiguration.class
)
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
