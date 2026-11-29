package tn.souktn.gateway.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.EmptyResponse;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.loadbalancer.core.NoopServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ReactorLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import reactor.core.publisher.Mono;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Intentionally NOT annotated with @Configuration so it is only loaded
 * inside the "payment" LoadBalancer child context.
 */
public class PaymentLeastRequestsLoadBalancerConfig {

    @Bean
    public ReactorLoadBalancer<ServiceInstance> leastRequestsLoadBalancer(
            Environment environment,
            LoadBalancerClientFactory loadBalancerClientFactory) {
        String name = environment.getProperty(LoadBalancerClientFactory.PROPERTY_NAME);
        return new LeastRequestsLoadBalancer(
                loadBalancerClientFactory.getLazyProvider(name, ServiceInstanceListSupplier.class)
        );
    }

    static class LeastRequestsLoadBalancer implements ReactorServiceInstanceLoadBalancer {

        private final ObjectProvider<ServiceInstanceListSupplier> supplierProvider;
        private final ConcurrentHashMap<String, AtomicInteger> requestCounts = new ConcurrentHashMap<>();

        LeastRequestsLoadBalancer(ObjectProvider<ServiceInstanceListSupplier> supplierProvider) {
            this.supplierProvider = supplierProvider;
        }

        @Override
        public Mono<Response<ServiceInstance>> choose(Request request) {
            ServiceInstanceListSupplier supplier = supplierProvider.getIfAvailable(NoopServiceInstanceListSupplier::new);
            return supplier.get(request).next().map(this::pickLeastUsed);
        }

        private Response<ServiceInstance> pickLeastUsed(List<ServiceInstance> instances) {
            if (instances == null || instances.isEmpty()) {
                return new EmptyResponse();
            }
            ServiceInstance chosen = instances.stream()
                    .min(Comparator.comparingInt(inst ->
                            requestCounts.computeIfAbsent(inst.getInstanceId(), k -> new AtomicInteger(0)).get()))
                    .orElse(instances.get(0));
            requestCounts.computeIfAbsent(chosen.getInstanceId(), k -> new AtomicInteger(0)).incrementAndGet();
            return new DefaultResponse(chosen);
        }
    }
}
