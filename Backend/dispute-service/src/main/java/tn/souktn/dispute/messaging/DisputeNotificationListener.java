package tn.souktn.dispute.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.dispute.entity.DisputeNotification;
import tn.souktn.dispute.repository.DisputeNotificationRepository;

import java.util.Map;

/**
 * Consommateur RabbitMQ (A2) : à chaque ouverture ou changement de statut d'un litige,
 * le client et le vendeur concernés reçoivent une notification (enregistrée en base et affichée en console).
 * Un futur microservice Notification pourra consommer les mêmes messages avec sa propre queue.
 */
@Component
public class DisputeNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(DisputeNotificationListener.class);

    private final DisputeNotificationRepository notifications;

    public DisputeNotificationListener(DisputeNotificationRepository notifications) {
        this.notifications = notifications;
    }

    @RabbitListener(queues = RabbitMQConfig.NOTIFICATION_QUEUE)
    public void onDisputeEvent(String message) {
        try {
            Map<String, String> f = DisputeEvent.parse(message);
            Long disputeId = Long.valueOf(f.get("disputeId"));
            Long customerId = Long.valueOf(f.get("customerId"));
            Long vendorId = Long.valueOf(f.get("vendorId"));

            String text;
            if ("OPENED".equals(f.get("event"))) {
                text = "Un litige #" + disputeId + " a été ouvert sur la commande " + f.get("orderId") + ".";
            } else {
                text = "Le litige #" + disputeId + " est passé de " + f.get("oldStatus")
                        + " à " + f.get("newStatus") + ".";
            }

            notifications.save(new DisputeNotification(disputeId, "CUSTOMER", customerId, text));
            notifications.save(new DisputeNotification(disputeId, "VENDOR", vendorId, text));

            System.out.println("=== NOTIFICATION client " + customerId + " et vendeur " + vendorId + " : " + text);
        } catch (RuntimeException ex) {
            // On ne relance pas l'erreur : un message invalide ne doit pas être redistribué à l'infini
            log.error("Message de litige illisible ignoré : {} ({})", message, ex.getMessage());
        }
    }
}
