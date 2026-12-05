package tn.souktn.dispute.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

// name = nom du service dans Eureka (aucune URL ni port en dur)
@FeignClient(name = "ORDER")
public interface OrderClient {

    @GetMapping("/api/orders/{id}")
    OrderDto findById(@PathVariable("id") Long id);
}
