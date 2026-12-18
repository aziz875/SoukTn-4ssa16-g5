package com.example.orderservice.client;

import com.example.orderfeignconfig.UserFeignConfiguration;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "USER", configuration = UserFeignConfiguration.class)
public interface UserClient {

    @GetMapping("/api/users/{id}")
    void findById(@PathVariable("id") String id);
}
