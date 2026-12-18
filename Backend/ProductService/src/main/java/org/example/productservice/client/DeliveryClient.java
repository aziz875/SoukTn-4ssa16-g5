package org.example.productservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@FeignClient(name = "DELIVERY")
public interface DeliveryClient {
    @GetMapping("/api/deliveries")
    List<Object> getAllDeliveries();
}
