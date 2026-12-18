package tn.souktn.notification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.souktn.notification.dto.OrderNotificationRecipient;

@FeignClient(name = "ORDER", path = "/api/orders")
public interface OrderNotificationClient {

    @GetMapping("/{orderId}")
    OrderNotificationRecipient findRecipient(@PathVariable("orderId") Long orderId);
}
