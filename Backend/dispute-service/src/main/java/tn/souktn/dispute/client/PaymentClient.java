package tn.souktn.dispute.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

// name = nom du service dans Eureka (spring.application.name de payment-service)
@FeignClient(name = "PAYMENT")
public interface PaymentClient {

    @GetMapping("/api/payments/order/{orderId}")
    PaymentDto findPaymentByOrderId(@PathVariable("orderId") Long orderId);

    @GetMapping("/api/refunds/dispute/{disputeId}")
    List<RefundDto> findRefundsByDispute(@PathVariable("disputeId") Long disputeId);

    @PostMapping("/api/refunds")
    RefundDto createRefund(@RequestBody RefundRequest request);

    @GetMapping("/api/payments/holds/order/{orderId}")
    List<HoldDto> findHoldsByOrder(@PathVariable("orderId") Long orderId);
}
