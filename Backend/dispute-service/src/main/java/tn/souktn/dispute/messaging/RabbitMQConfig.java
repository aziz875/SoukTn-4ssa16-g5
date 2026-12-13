package tn.souktn.dispute.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Dispute publie ses événements sur l'exchange "dispute.exchange" (type topic).
 * Chaque service intéressé crée sa propre queue liée à cet exchange :
 *  - payment      : payment.dispute.queue       (gel / dégel du paiement, A1)
 *  - dispute      : dispute.notification.queue  (notifications client et vendeur, A2)
 */
@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE = "dispute.exchange";
    public static final String NOTIFICATION_QUEUE = "dispute.notification.queue";
    public static final String ROUTING_PATTERN = "dispute.#";

    public static final String KEY_OPENED = "dispute.opened";
    public static final String KEY_STATUS_CHANGED = "dispute.status.changed";

    @Bean
    public TopicExchange disputeExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue notificationQueue() {
        return new Queue(NOTIFICATION_QUEUE, true);
    }

    @Bean
    public Binding notificationBinding(Queue notificationQueue, TopicExchange disputeExchange) {
        return BindingBuilder.bind(notificationQueue).to(disputeExchange).with(ROUTING_PATTERN);
    }
}
