package tn.souktn.dispute.client;

import java.math.BigDecimal;

/** Article d'une commande (réponse du service order). shopId = boutique du vendeur. */
public record OrderItemDto(Long id, Long productId, String productName, Long shopId,
                           BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
}
