package tn.souktn.delivery.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentDto(
        Long id,
        Long orderId,
        String userId,
        BigDecimal amount,
        String currency,
        String status,
        String method,
        String providerRef,
        LocalDateTime createdAt
) {
}
