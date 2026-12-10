package tn.souktn.delivery.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.souktn.delivery.dto.PaymentDto;

@FeignClient(name = "payment")
public interface PaymentClient {

    @GetMapping("/api/payments/order/{orderId}")
    PaymentDto findByOrderId(@PathVariable("orderId") Long orderId);
}
