package tn.souktn.dispute.client;

import java.time.LocalDateTime;

/** Champs de la réponse du service delivery utiles aux litiges. */
public record DeliveryDto(Long id, Long orderId, String status, String trackingNumber,
                          LocalDateTime deliveredAt, LocalDateTime createdAt, Long returnForDisputeId) {
}
