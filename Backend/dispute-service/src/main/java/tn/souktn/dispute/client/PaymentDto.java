package tn.souktn.dispute.client;

import java.math.BigDecimal;

/** Champs de la réponse du service payment utiles aux litiges. */
public record PaymentDto(Long id, Long orderId, String userId, BigDecimal amount, String status) {
}
