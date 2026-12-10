package tn.souktn.delivery.dto;

import java.time.LocalDateTime;

public record DeliveryEvent(
        String eventType,
        Long deliveryId,
        Long orderId,
        Long driverId,
        String status,
        LocalDateTime occurredAt
) {
}
