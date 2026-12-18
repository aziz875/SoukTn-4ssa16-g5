package com.example.orderservice.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OrderRabbitConfig {

    public static final String QUEUE = "order.dispute.queue";
    public static final String ORDER_EXCHANGE = "marketplace.events";
    public static final String ORDER_CREATED_ROUTING_KEY = "order.created";

    @Bean
    public TopicExchange disputeExchange() {
        return new TopicExchange("dispute.exchange", true, false);
    }

    @Bean
    public TopicExchange orderExchange() {
        return new TopicExchange(ORDER_EXCHANGE, true, false);
    }

    @Bean
    public Queue orderDisputeQueue() {
        return new Queue(QUEUE, true);
    }

    @Bean
    public Binding orderDisputeBinding() {
        return BindingBuilder.bind(orderDisputeQueue()).to(disputeExchange()).with("dispute.closed");
    }
}
