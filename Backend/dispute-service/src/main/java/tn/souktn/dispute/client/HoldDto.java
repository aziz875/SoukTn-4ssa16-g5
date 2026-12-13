package tn.souktn.dispute.client;

import java.time.LocalDateTime;

/** Gel de paiement créé par le service payment quand un litige est ouvert (A1). */
public record HoldDto(Long id, Long paymentId, Long orderId, Long disputeId, boolean active,
                      String reason, LocalDateTime createdAt, LocalDateTime releasedAt) {
}
