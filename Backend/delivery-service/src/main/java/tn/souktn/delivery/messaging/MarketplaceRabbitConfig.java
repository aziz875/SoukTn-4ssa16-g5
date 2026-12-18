package tn.souktn.delivery.messaging;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Delivery écoute payment.completed sur l'exchange "marketplace.events" (déclaré à l'identique par
 * les autres services). Une queue dédiée + sa Dead Letter Queue : un message en échec n'est pas perdu.
 */
@Configuration
public class MarketplaceRabbitConfig {

    public static final String EXCHANGE = "marketplace.events";
    public static final String PAYMENT_QUEUE = "delivery.payment-completed";

    @Bean
    public Declarables deliveryMarketplaceTopology() {
        TopicExchange marketplace = new TopicExchange(EXCHANGE, true, false);
        Queue payments = QueueBuilder.durable(PAYMENT_QUEUE)
                .deadLetterExchange("").deadLetterRoutingKey(PAYMENT_QUEUE + ".dlq").build();
        return new Declarables(marketplace, payments, new Queue(PAYMENT_QUEUE + ".dlq"),
                BindingBuilder.bind(payments).to(marketplace).with("payment.completed"));
    }
}
