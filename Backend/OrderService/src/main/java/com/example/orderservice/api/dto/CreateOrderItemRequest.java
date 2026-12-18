package com.example.orderservice.api.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateOrderItemRequest(
        @NotNull @Positive Long orderId,
        @NotNull @Positive Long productId,
        @Positive int quantity) {
}
