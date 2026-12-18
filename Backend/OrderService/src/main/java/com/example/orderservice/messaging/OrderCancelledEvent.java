package com.example.orderservice.messaging;

import com.example.orderservice.entity.Order;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.json.JsonMapper;

public record OrderCancelledEvent(String message) {

    public static OrderCancelledEvent from(Order order) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event", "ORDER_CANCELLED");
        body.put("eventId", UUID.randomUUID().toString());
        body.put("orderId", order.getId());
        body.put("userId", order.getUserId());
        return new OrderCancelledEvent(JsonMapper.builder().build().writeValueAsString(body));
    }
}
