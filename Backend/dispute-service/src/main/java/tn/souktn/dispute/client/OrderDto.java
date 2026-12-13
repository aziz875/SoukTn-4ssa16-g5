package tn.souktn.dispute.client;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Champs de la réponse du service order utiles aux litiges. */
public record OrderDto(Long id, String orderNumber, String userId, String status,
                       BigDecimal totalAmount, LocalDateTime createdAt) {
}
