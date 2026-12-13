package tn.souktn.payment.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Payment écoute les événements publiés par le service dispute sur "dispute.exchange".
 * L'exchange est déclaré avec les mêmes paramètres que côté dispute (topic, durable).
 * Démarrez payment au moins une fois pour que sa queue existe : ensuite, les messages
 * envoyés pendant qu'il est arrêté sont conservés et traités à son redémarrage.
 */
@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE = "dispute.exchange";
    public static final String PAYMENT_DISPUTE_QUEUE = "payment.dispute.queue";

    @Bean
    public TopicExchange disputeExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue paymentDisputeQueue() {
        return new Queue(PAYMENT_DISPUTE_QUEUE, true);
    }

    @Bean
    public Binding paymentDisputeBinding(Queue paymentDisputeQueue, TopicExchange disputeExchange) {
        return BindingBuilder.bind(paymentDisputeQueue).to(disputeExchange).with("dispute.#");
    }
}
