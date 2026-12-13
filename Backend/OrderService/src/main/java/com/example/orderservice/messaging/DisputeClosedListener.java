package com.example.orderservice.messaging;

import com.example.orderservice.entity.Order;
import com.example.orderservice.repository.OrderRepository;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Un litige DEFECTIVE accepté sur toute la commande fait passer celle-ci en RETURNED. */
@Component
public class DisputeClosedListener {

    private static final Logger log = LoggerFactory.getLogger(DisputeClosedListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final OrderRepository orders;

    public DisputeClosedListener(OrderRepository orders) {
        this.orders = orders;
    }

    @Transactional
    @RabbitListener(queues = OrderRabbitConfig.QUEUE)
    public void onDisputeClosed(String message) {
        Long orderId;
        try {
            Map<?, ?> fields = JSON.readValue(message, Map.class);
            if (!"RESOLVED".equals(fields.get("newStatus"))
                    || !"DEFECTIVE".equals(fields.get("reasonType"))
                    || fields.get("orderItemId") != null) {
                return; // rejet, colis jamais reçu, ou retour d'un seul article
            }
            orderId = Long.valueOf(String.valueOf(fields.get("orderId")));
        } catch (RuntimeException ex) {
            log.error("Message de litige illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }
        Order order = orders.findById(orderId).orElse(null);
        if (order != null && order.markReturned()) {
            log.info("Commande {} -> RETURNED", orderId);
        }
    }
}
