package tn.souktn.dispute.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.dispute.service.DisputeService;

import java.util.Map;

/**
 * Consommateur RabbitMQ (A4) : réagit aux changements de statut de livraison publiés par delivery-service.
 *  DELIVERED -> les litiges NOT_RECEIVED encore ouverts passent en UNDER_REVIEW (livraison confirmée : à vérifier)
 *  CANCELLED -> les litiges NOT_RECEIVED actifs deviennent prioritaires (le colis n'a jamais été expédié)
 *
 *  FAILED, RETURNED -> un litige NOT_RECEIVED est ouvert automatiquement s'il n'y en a aucun
 *
 * Message reçu (JSON) : {"orderId":6,"newStatus":"DELIVERED","deliveredAt":"2026-12-13T10:00:00", ...}
 *
 * Un message illisible est ignoré (inutile de le réessayer). Une vraie erreur de traitement (base de données
 * indisponible...) est relancée : après les tentatives configurées, le message part dans la DLQ.
 */
@Component
public class DeliveryEventListener {

    private static final Logger log = LoggerFactory.getLogger(DeliveryEventListener.class);

    private final DisputeService service;

    public DeliveryEventListener(DisputeService service) {
        this.service = service;
    }

    @RabbitListener(queues = DeliveryEventsRabbitConfig.DELIVERY_QUEUE)
    public void onDeliveryEvent(String message) {
        Long orderId;
        String newStatus;
        String deliveredAt;
        try {
            Map<String, String> f = DisputeEvent.parse(message);
            String returnFor = f.get("returnForDisputeId");
            if (returnFor != null && !returnFor.isBlank()) {
                return; // enlèvement d'un retour : ne concerne pas la livraison de la commande
            }
            orderId = Long.valueOf(f.get("orderId"));
            newStatus = f.get("newStatus");
            deliveredAt = f.get("deliveredAt");
            if (newStatus == null || newStatus.isBlank()) {
                throw new IllegalArgumentException("newStatus absent");
            }
        } catch (RuntimeException ex) {
            log.error("Message de livraison illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }

        int affected = service.onDeliveryStatusChanged(orderId, newStatus, deliveredAt);
        log.info("Livraison de la commande {} -> {} : {} litige(s) mis à jour", orderId, newStatus, affected);
    }
}
