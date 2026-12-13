package tn.souktn.dispute.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

// name = nom du service dans Eureka (spring.application.name de delivery-service)
@FeignClient(name = "DELIVERY")
public interface DeliveryClient {

    @GetMapping("/api/deliveries/order/{orderId}")
    List<DeliveryDto> findByOrderId(@PathVariable("orderId") Long orderId);

    @GetMapping("/api/deliveries/{id}/tracking-events")
    List<TrackingEventDto> findTrackingEvents(@PathVariable("id") Long deliveryId);
}
