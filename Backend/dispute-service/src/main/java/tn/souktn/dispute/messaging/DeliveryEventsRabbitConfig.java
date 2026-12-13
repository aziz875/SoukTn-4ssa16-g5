package tn.souktn.dispute.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Dispute écoute aussi les événements du service delivery (A4) :
 *   delivery.exchange (topic)  --delivery.#-->  dispute.delivery.queue
 *
 * Si le traitement d'un message échoue plusieurs fois (voir spring.rabbitmq.listener.simple.retry dans
 * application.yml), RabbitMQ l'envoie dans la Dead Letter Queue "dispute.delivery.dlq" au lieu de le perdre
 * ou de le redistribuer sans fin. Elle est consultable dans l'interface RabbitMQ (http://localhost:15672).
 *
 * L'exchange "delivery.exchange" est déclaré avec les mêmes paramètres que côté delivery-service.
 */
@Configuration
public class DeliveryEventsRabbitConfig {

    public static final String DELIVERY_EXCHANGE = "delivery.exchange";
    public static final String DELIVERY_ROUTING_PATTERN = "delivery.#";
    public static final String DELIVERY_QUEUE = "dispute.delivery.queue";

    public static final String DEAD_LETTER_EXCHANGE = "dispute.dlx";
    public static final String DELIVERY_DEAD_LETTER_QUEUE = "dispute.delivery.dlq";

    @Bean
    public TopicExchange deliveryExchange() {
        return new TopicExchange(DELIVERY_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange disputeDeadLetterExchange() {
        return new DirectExchange(DEAD_LETTER_EXCHANGE, true, false);
    }

    @Bean
    public Queue disputeDeliveryQueue() {
        return QueueBuilder.durable(DELIVERY_QUEUE)
                .deadLetterExchange(DEAD_LETTER_EXCHANGE)
                .deadLetterRoutingKey(DELIVERY_DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    public Queue disputeDeliveryDeadLetterQueue() {
        return new Queue(DELIVERY_DEAD_LETTER_QUEUE, true);
    }

    @Bean
    public Binding disputeDeliveryBinding() {
        return BindingBuilder.bind(disputeDeliveryQueue()).to(deliveryExchange()).with(DELIVERY_ROUTING_PATTERN);
    }

    @Bean
    public Binding disputeDeliveryDeadLetterBinding() {
        return BindingBuilder.bind(disputeDeliveryDeadLetterQueue())
                .to(disputeDeadLetterExchange()).with(DELIVERY_DEAD_LETTER_QUEUE);
    }
}
