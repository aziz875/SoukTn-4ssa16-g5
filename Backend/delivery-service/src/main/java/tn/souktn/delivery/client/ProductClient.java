package tn.souktn.delivery.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

@FeignClient(name = "PRODUCTSERVICE")
public interface ProductClient {
    @GetMapping("/api/products")
    List<Object> getAllProducts();
}
