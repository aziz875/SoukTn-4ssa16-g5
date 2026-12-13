package tn.souktn.delivery.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Delivery publie ses changements de statut sur l'exchange "delivery.exchange" (topic, durable).
 * Il écoute aussi dispute.closed pour créer l'enlèvement d'un retour.
 */
@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE = "delivery.exchange";
    public static final String KEY_STATUS_CHANGED = "delivery.status.changed";
    public static final String DISPUTE_QUEUE = "delivery.dispute.queue";

    @Bean
    public TopicExchange deliveryExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange disputeExchange() {
        return new TopicExchange("dispute.exchange", true, false);
    }

    @Bean
    public Queue deliveryDisputeQueue() {
        return new Queue(DISPUTE_QUEUE, true);
    }

    @Bean
    public Binding deliveryDisputeBinding() {
        return BindingBuilder.bind(deliveryDisputeQueue()).to(disputeExchange()).with("dispute.closed");
    }
}
