package tn.souktn.payment.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import tn.souktn.payment.config.MarketplaceRabbitConfig;

/**
 * Producteur RabbitMQ : le message part seulement APRÈS le commit en base.
 * Si RabbitMQ est arrêté, le paiement est quand même enregistré : on journalise seulement l'échec.
 */
@Component
public class PaymentEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(PaymentEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public PaymentEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void publish(PaymentStatusEvent event) {
        try {
            rabbitTemplate.convertAndSend(MarketplaceRabbitConfig.EXCHANGE, event.routingKey(), event.toMessage());
            log.info("Message RabbitMQ envoyé [{}] pour la commande {}", event.routingKey(), event.orderId());
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible : message [{}] pour la commande {} non envoyé ({})",
                    event.routingKey(), event.orderId(), ex.getMessage());
        }
    }
}
