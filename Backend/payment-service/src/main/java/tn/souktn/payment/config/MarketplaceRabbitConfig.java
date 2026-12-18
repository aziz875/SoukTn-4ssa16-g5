package tn.souktn.payment.config;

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
    public static final String CREATED_QUEUE = "payment.order-created";
    public static final String CANCELLED_QUEUE = "payment.order-cancelled";

    @Bean
    public Declarables paymentMarketplaceTopology() {
        TopicExchange marketplace = new TopicExchange(EXCHANGE, true, false);
        Queue created = durable(CREATED_QUEUE);
        Queue cancelled = durable(CANCELLED_QUEUE);
        return new Declarables(marketplace, created, cancelled,
                new Queue(CREATED_QUEUE + ".dlq"), new Queue(CANCELLED_QUEUE + ".dlq"),
                BindingBuilder.bind(created).to(marketplace).with("order.created"),
                BindingBuilder.bind(cancelled).to(marketplace).with("order.cancelled"));
    }

    private static Queue durable(String name) {
        return QueueBuilder.durable(name).deadLetterExchange("").deadLetterRoutingKey(name + ".dlq").build();
    }
}
