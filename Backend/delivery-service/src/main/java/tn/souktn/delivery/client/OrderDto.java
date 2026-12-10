package tn.souktn.delivery.client;

import java.math.BigDecimal;

public record OrderDto(
        Long id,
        String orderNumber,
        String userId,
        String status,
        BigDecimal totalAmount,
        String shippingAddress
) {
}
