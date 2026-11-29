package tn.souktn.gateway.config;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

/**
 * Registers a Least-Requests load balancing strategy for the "payment" service
 * (distinct from RoundRobin and Random).
 */
@Configuration
@LoadBalancerClient(name = "payment", configuration = PaymentLeastRequestsLoadBalancerConfig.class)
public class PaymentLoadBalancerConfig {
}
