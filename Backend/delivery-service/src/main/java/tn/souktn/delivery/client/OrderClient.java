package tn.souktn.delivery.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "ORDER")
public interface OrderClient {

    @GetMapping("/api/orders/{id}")
    OrderDto findById(@PathVariable("id") Long id);
}
