package tn.souktn.delivery.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.delivery.entity.Delivery;
import tn.souktn.delivery.entity.DeliveryStatus;
import tn.souktn.delivery.entity.DeliveryTrackingEvent;
import tn.souktn.delivery.repository.DeliveryRepository;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/**
 * Consommateur RabbitMQ : payment.completed -> création automatique de la livraison (PENDING) avec son
 * numéro de suivi et sa première étape de suivi. L'adresse arrive dans le message : aucun appel synchrone.
 *
 * Idempotent : si une livraison (hors enlèvement de retour) existe déjà pour la commande, le message est ignoré.
 * Le nom, le téléphone et la ville ne sont pas dans l'événement : valeurs par défaut, à compléter ensuite
 * par l'administrateur via PUT /api/deliveries/{id} avant l'affectation à un livreur.
 */
@Component
public class PaymentCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentCompletedListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final DeliveryRepository deliveries;

    public PaymentCompletedListener(DeliveryRepository deliveries) {
        this.deliveries = deliveries;
    }

    @Transactional
    @RabbitListener(queues = MarketplaceRabbitConfig.PAYMENT_QUEUE)
    public void onPaymentCompleted(String message) {
        Long orderId;
        String userId;
        String address;
        try {
            Map<?, ?> f = JSON.readValue(message, Map.class);
            orderId = Long.valueOf(String.valueOf(f.get("orderId")));
            userId = String.valueOf(f.get("userId"));
            Object rawAddress = f.get("shippingAddress");
            address = rawAddress == null || String.valueOf(rawAddress).isBlank()
                    ? "Adresse non renseignée" : String.valueOf(rawAddress);
        } catch (RuntimeException ex) {
            log.error("Message payment.completed illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }

        boolean alreadyCreated = deliveries.findByOrderId(orderId).stream()
                .anyMatch(d -> d.getReturnForDisputeId() == null);
        if (alreadyCreated) {
            log.info("Livraison déjà créée pour la commande {} : message ignoré", orderId);
            return;
        }

        String city = cityOf(address);
        Delivery delivery = new Delivery();
        delivery.setOrderId(orderId);
        delivery.setUserId(userId);
        delivery.setCustomerName("Client " + userId);
        delivery.setCustomerPhone("Non renseigné");
        delivery.setShippingAddress(address);
        delivery.setCity(city);
        delivery.setStatus(DeliveryStatus.PENDING);
        delivery.addTrackingEvent(new DeliveryTrackingEvent(
                DeliveryStatus.PENDING, city, "Delivery created after payment"));
        Delivery saved = deliveries.save(delivery);
        log.info("Commande {} payée -> livraison {} créée ({})", orderId, saved.getId(), saved.getTrackingNumber());
    }

    /** Dernier élément de l'adresse (après la dernière virgule) ; "Non renseignée" si vide. */
    private static String cityOf(String address) {
        String[] parts = address.split(",");
        String last = parts[parts.length - 1].trim();
        return last.isEmpty() ? "Non renseignée" : last;
    }
}
