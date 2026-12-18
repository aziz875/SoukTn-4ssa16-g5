package com.example.orderservice.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "ProductService", configuration = com.example.orderfeignconfig.UserFeignConfiguration.class)
public interface CatalogClient {

    @GetMapping("/api/products/{id}")
    CatalogProductResponse getById(@PathVariable("id") Long id);
}
