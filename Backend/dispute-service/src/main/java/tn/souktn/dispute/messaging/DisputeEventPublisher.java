package tn.souktn.dispute.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Producteur RabbitMQ (asynchrone).
 * Le message part seulement APRÈS le commit en base : si la transaction échoue, rien n'est envoyé.
 * Si RabbitMQ est arrêté, le litige est quand même enregistré (on journalise seulement l'échec).
 */
@Component
public class DisputeEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(DisputeEventPublisher.class);

    private final RabbitTemplate rabbitTemplate;

    public DisputeEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void publish(DisputeEvent event) {
        try {
            rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE, event.routingKey(), event.toMessage());
            log.info("Message RabbitMQ envoyé [{}] : {}", event.routingKey(), event.toMessage());
        } catch (AmqpException ex) {
            log.warn("RabbitMQ indisponible : message [{}] non envoyé ({})", event.routingKey(), ex.getMessage());
        }
    }
}
