package tn.souktn.gateway.config;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

/**
 * Registers RandomLoadBalancer only for the "delivery" service;
 * all other services keep the default RoundRobinLoadBalancer.
 */
@Configuration
@LoadBalancerClient(name = "delivery", configuration = DeliveryRandomLoadBalancerConfig.class)
public class DeliveryLoadBalancerConfig {
}
