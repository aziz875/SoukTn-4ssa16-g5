package tn.souktn.delivery.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Producteur RabbitMQ (asynchrone). Le message part seulement APRÈS le commit en base.
 * Si RabbitMQ est arrêté, la livraison est quand même mise à jour : on journalise seulement l'échec.
 */
@Component
public class DeliveryEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(DeliveryEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public DeliveryEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void publish(DeliveryStatusChangedEvent event) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE, RabbitMQConfig.KEY_STATUS_CHANGED,
                    event.toMessage());
            log.info("Message RabbitMQ envoyé [{}] : {}", RabbitMQConfig.KEY_STATUS_CHANGED, event.toMessage());
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible : message [{}] non envoyé ({})",
                    RabbitMQConfig.KEY_STATUS_CHANGED, ex.getMessage());
        }
    }
}
