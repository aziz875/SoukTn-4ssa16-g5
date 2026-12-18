package com.example.orderservice.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class OrderCreatedPublisher {

    private static final Logger log = LoggerFactory.getLogger(OrderCreatedPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public OrderCreatedPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void publish(OrderCreatedEvent event) {
        try {
            rabbitTemplate.convertAndSend(
                    OrderRabbitConfig.ORDER_EXCHANGE,
                    OrderRabbitConfig.ORDER_CREATED_ROUTING_KEY,
                    event.toMessage());
            log.info("RabbitMQ event published [{}] for order {}",
                    OrderRabbitConfig.ORDER_CREATED_ROUTING_KEY, event.orderId());
        } catch (AmqpException ex) {
            log.warn("RabbitMQ unavailable: event [{}] for order {} was not sent ({})",
                    OrderRabbitConfig.ORDER_CREATED_ROUTING_KEY, event.orderId(), ex.getMessage());
        }
    }
}
