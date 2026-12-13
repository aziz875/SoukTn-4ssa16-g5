package tn.souktn.dispute.client;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Champs de la réponse du service order utiles aux litiges (dont les articles : shopId, prix, quantité). */
public record OrderDto(Long id, String orderNumber, String userId, String status,
                       BigDecimal totalAmount, LocalDateTime createdAt, List<OrderItemDto> items) {

    /** Liste jamais nulle, même si le service order ne renvoie pas d'articles. */
    public List<OrderItemDto> safeItems() {
        return items == null ? List.of() : items;
    }
}
