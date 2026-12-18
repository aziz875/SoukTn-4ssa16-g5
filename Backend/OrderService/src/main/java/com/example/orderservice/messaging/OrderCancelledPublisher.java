package com.example.orderservice.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OrderCancelledPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderCancelledPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public OrderCancelledPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(OrderCancelledEvent event) {
        try {
            rabbitTemplate.convertAndSend(OrderRabbitConfig.ORDER_EXCHANGE, "order.cancelled", event.message());
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible : order.cancelled non envoyé ({})", ex.getMessage());
        }
    }
}
