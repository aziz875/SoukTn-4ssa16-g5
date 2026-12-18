package tn.souktn.dispute.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.dispute.entity.DisputeNotification;
import tn.souktn.dispute.repository.DisputeNotificationRepository;

import java.util.Map;

/**
 * Consommateur RabbitMQ (A2) : à chaque événement de litige, les personnes concernées sont notifiées
 * (notifications enregistrées en base et affichées en console) :
 *  - OPENED         : client + vendeur
 *  - STATUS_CHANGED : client + vendeur
 *  - ESCALATED      : administrateur (file séparée dispute.admin.queue)
 *  - REMINDER       : vendeur seulement (sa réponse est attendue avant l'escalade)
 *
 * Idempotent : un message déjà traité (même eventId) est ignoré, pour éviter les notifications en double
 * si RabbitMQ redistribue le message.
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
            String eventId = f.get("eventId");
            if (eventId != null && !eventId.isBlank() && notifications.existsByEventId(eventId)) {
                log.info("Événement {} déjà traité : ignoré", eventId);
                return;
            }

            // ESCALATED est traité par la file admin, CLOSED est destiné aux autres services
            if ("ESCALATED".equals(f.get("event")) || "CLOSED".equals(f.get("event"))) {
                return;
            }

            Long disputeId = Long.valueOf(f.get("disputeId"));
            String customerId = f.get("customerId");
            Long vendorId = Long.valueOf(f.get("vendorId"));
            String event = f.get("event");
            String id = (eventId == null || eventId.isBlank()) ? null : eventId;

            switch (event == null ? "" : event) {
                case "OPENED" -> {
                    String text = "Un litige #" + disputeId + " a été ouvert sur la commande " + f.get("orderId") + ".";
                    notifyCustomerAndVendor(disputeId, customerId, vendorId, text, id);
                }
                case "REMINDER" -> {
                    String text = "Le litige #" + disputeId + " (commande " + f.get("orderId")
                            + ") attend votre réponse : sans réponse, il sera escaladé automatiquement.";
                    notifications.save(new DisputeNotification(disputeId, "VENDOR", String.valueOf(vendorId), text, id));
                    System.out.println("=== RAPPEL vendeur " + vendorId + " : " + text);
                }
                default -> {
                    String text = "Le litige #" + disputeId + " est passé de " + f.get("oldStatus")
                            + " à " + f.get("newStatus") + ".";
                    notifyCustomerAndVendor(disputeId, customerId, vendorId, text, id);
                }
            }
        } catch (RuntimeException ex) {
            // On ne relance pas l'erreur : un message invalide ne doit pas être redistribué à l'infini
            log.error("Message de litige illisible ignoré : {} ({})", message, ex.getMessage());
        }
    }

    /** File de l'administrateur : litiges escaladés. */
    @RabbitListener(queues = RabbitMQConfig.ADMIN_QUEUE)
    public void onEscalation(String message) {
        try {
            Map<String, String> f = DisputeEvent.parse(message);
            String eventId = f.get("eventId");
            if (eventId != null && !eventId.isBlank() && notifications.existsByEventId(eventId)) {
                return;
            }
            Long disputeId = Long.valueOf(f.get("disputeId"));
            String text = "Le litige #" + disputeId + " (commande " + f.get("orderId")
                    + ") a été escaladé : une décision de l'administrateur est nécessaire.";
            notifications.save(new DisputeNotification(disputeId, "ADMIN", "0", text, eventId));
            System.out.println("=== NOTIFICATION admin : " + text);
        } catch (RuntimeException ex) {
            log.error("Message d'escalade illisible ignoré : {} ({})", message, ex.getMessage());
        }
    }

    private void notifyCustomerAndVendor(Long disputeId, String customerId, Long vendorId, String text, String eventId) {
        notifications.save(new DisputeNotification(disputeId, "CUSTOMER", customerId, text, eventId));
        notifications.save(new DisputeNotification(disputeId, "VENDOR", String.valueOf(vendorId), text, eventId));
        System.out.println("=== NOTIFICATION client " + customerId + " et vendeur " + vendorId + " : " + text);
    }
}
