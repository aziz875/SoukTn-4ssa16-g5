package org.example.productservice.config;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Catalog écoute payment.completed sur l'exchange "marketplace.events" pour décrémenter le stock.
 * La queue est durable : si le service est arrêté, le message attend et le stock est décrémenté au redémarrage.
 * Un message en échec va dans catalog.payment-completed.dlq.
 */
@Configuration
public class MarketplaceRabbitConfig {

    public static final String EXCHANGE = "marketplace.events";
    public static final String PAYMENT_QUEUE = "catalog.payment-completed";

    @Bean
    public Declarables catalogMarketplaceTopology() {
        TopicExchange marketplace = new TopicExchange(EXCHANGE, true, false);
        Queue payments = QueueBuilder.durable(PAYMENT_QUEUE)
                .deadLetterExchange("").deadLetterRoutingKey(PAYMENT_QUEUE + ".dlq").build();
        return new Declarables(marketplace, payments, new Queue(PAYMENT_QUEUE + ".dlq"),
                BindingBuilder.bind(payments).to(marketplace).with("payment.completed"));
    }
}
