package com.example.orderservice.messaging;

import com.example.orderservice.entity.Order;
import com.example.orderservice.entity.OrderStatus;
import com.example.orderservice.repository.OrderRepository;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** PAYMENT_COMPLETED / PAYMENT_FAILED / DELIVERY_UPDATED. Une transition déjà faite n'est pas rejouée. */
@Component
public class OrderEventsListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventsListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OrderRepository orders;

    public OrderEventsListener(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional
    @RabbitListener(queues = MarketplaceRabbitConfig.PAYMENT_QUEUE)
    public void onPayment(String message) {
        Map<?, ?> fields = JSON.readValue(message, Map.class);
        Order order = find(fields);
        if (order == null || order.getStatus() != OrderStatus.PENDING) {
            return;
        }
        if ("PAYMENT_COMPLETED".equals(fields.get("event"))) {
            order.changeStatus(OrderStatus.CONFIRMED);
        } else if ("PAYMENT_FAILED".equals(fields.get("event"))) {
            order.changeStatus(OrderStatus.CANCELLED);
        }
        log.info("Commande {} -> {}", order.getId(), order.getStatus());
    }

    @Transactional
    @RabbitListener(queues = MarketplaceRabbitConfig.DELIVERY_QUEUE)
    public void onDelivery(String message) {
        Map<?, ?> fields = JSON.readValue(message, Map.class);
        if (fields.get("returnForDisputeId") != null) {
            return;
        }
        Order order = find(fields);
        Object status = fields.get("newStatus");
        boolean delivered = "DELIVERED".equals(status);
        if (order == null || !(delivered || "PICKED_UP".equals(status) || "IN_TRANSIT".equals(status))) {
            return;
        }
        if (order.getStatus() == OrderStatus.CONFIRMED) {
            order.changeStatus(OrderStatus.SHIPPED);
        }
        if (delivered && order.getStatus() == OrderStatus.SHIPPED) {
            order.changeStatus(OrderStatus.DELIVERED);
        }
        log.info("Commande {} -> {}", order.getId(), order.getStatus());
    }

    private Order find(Map<?, ?> fields) {
        return orders.findById(Long.valueOf(String.valueOf(fields.get("orderId")))).orElse(null);
    }
}
