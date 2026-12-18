package com.example.orderservice.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MarketplaceRabbitConfig {

    public static final String EXCHANGE = "marketplace.events";
    public static final String PAYMENT_QUEUE = "order.payment";
    public static final String DELIVERY_QUEUE = "order.delivery";

    @Bean
    public Declarables orderMarketplaceTopology() {
        TopicExchange marketplace = new TopicExchange(EXCHANGE, true, false);
        TopicExchange delivery = new TopicExchange("delivery.exchange", true, false);
        Queue payments = durable(PAYMENT_QUEUE);
        Queue deliveries = durable(DELIVERY_QUEUE);
        return new Declarables(marketplace, delivery, payments, deliveries,
                new Queue(PAYMENT_QUEUE + ".dlq"), new Queue(DELIVERY_QUEUE + ".dlq"),
                BindingBuilder.bind(payments).to(marketplace).with("payment.*"),
                BindingBuilder.bind(deliveries).to(delivery).with("delivery.#"));
    }

    private static Queue durable(String name) {
        return QueueBuilder.durable(name).deadLetterExchange("").deadLetterRoutingKey(name + ".dlq").build();
    }
}
