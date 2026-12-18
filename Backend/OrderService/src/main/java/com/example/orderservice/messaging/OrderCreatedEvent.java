package com.example.orderservice.messaging;

import com.example.orderservice.entity.Order;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

public record OrderCreatedEvent(
        String eventId,
        String event,
        Long orderId,
        String orderNumber,
        String userId,
        String status,
        BigDecimal totalAmount,
        LocalDateTime createdAt,
        String shippingAddress,
        java.util.List<Line> items) {

    public record Line(Long productId, String productName, Long shopId, BigDecimal unitPrice, int quantity) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static OrderCreatedEvent from(Order order) {
        return new OrderCreatedEvent(
                UUID.randomUUID().toString(),
                "ORDER_CREATED",
                order.getId(),
                order.getOrderNumber(),
                order.getUserId(),
                order.getStatus().name(),
                order.getTotalAmount(),
                order.getCreatedAt(),
                order.getShippingAddress(),
                order.getItems().stream()
                        .map(i -> new Line(i.getProductId(), i.getProductName(), i.getShopId(),
                                i.getUnitPrice(), i.getQuantity()))
                        .toList());
    }

    public String toMessage() {
        return JSON.writeValueAsString(this);
    }
}
