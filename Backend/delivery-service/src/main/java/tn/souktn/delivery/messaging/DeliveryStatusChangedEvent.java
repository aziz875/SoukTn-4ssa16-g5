package tn.souktn.delivery.messaging;

import tn.souktn.delivery.entity.Delivery;
import tn.souktn.delivery.entity.DeliveryStatus;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Événement publié quand le statut d'une livraison change. Message RabbitMQ en JSON :
 * {"event":"DELIVERY_STATUS_CHANGED","eventId":"..","deliveryId":3,"orderId":6,"oldStatus":"IN_TRANSIT",
 *  "newStatus":"DELIVERED","deliveredAt":"2026-12-13T10:00:00", ...}
 * returnForDisputeId est renseigné quand la livraison est un enlèvement de retour.
 */
public record DeliveryStatusChangedEvent(String eventId, Long deliveryId, Long orderId, String userId, String trackingNumber,
                                         String oldStatus, String newStatus, LocalDateTime deliveredAt,
                                         Long returnForDisputeId) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static DeliveryStatusChangedEvent of(Delivery delivery, DeliveryStatus oldStatus) {
        return new DeliveryStatusChangedEvent(UUID.randomUUID().toString(), delivery.getId(), delivery.getOrderId(),
                delivery.getUserId(),
                delivery.getTrackingNumber(), oldStatus == null ? null : oldStatus.name(),
                delivery.getStatus().name(), delivery.getDeliveredAt(), delivery.getReturnForDisputeId());
    }

    public String toMessage() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event", "DELIVERY_STATUS_CHANGED");
        body.put("eventId", eventId);
        body.put("deliveryId", deliveryId);
        body.put("orderId", orderId);
        body.put("userId", userId);
        body.put("trackingNumber", trackingNumber);
        body.put("oldStatus", oldStatus);
        body.put("newStatus", newStatus);
        body.put("deliveredAt", deliveredAt == null ? null : deliveredAt.toString());
        body.put("returnForDisputeId", returnForDisputeId);
        return JSON.writeValueAsString(body);
    }
}
