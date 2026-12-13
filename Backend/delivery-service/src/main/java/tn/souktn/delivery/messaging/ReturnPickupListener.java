package tn.souktn.delivery.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.delivery.service.DeliveryService;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;

/** Un litige DEFECTIVE accepté crée l'enlèvement du retour chez le client. */
@Component
public class ReturnPickupListener {

    private static final Logger log = LoggerFactory.getLogger(ReturnPickupListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final DeliveryService deliveryService;

    public ReturnPickupListener(DeliveryService deliveryService) {
        this.deliveryService = deliveryService;
    }

    @RabbitListener(queues = RabbitMQConfig.DISPUTE_QUEUE)
    public void onDisputeClosed(String message) {
        Long disputeId;
        Long orderId;
        try {
            Map<?, ?> fields = JSON.readValue(message, Map.class);
            if (!"RESOLVED".equals(fields.get("newStatus")) || !"DEFECTIVE".equals(fields.get("reasonType"))) {
                return;
            }
            disputeId = Long.valueOf(String.valueOf(fields.get("disputeId")));
            orderId = Long.valueOf(String.valueOf(fields.get("orderId")));
        } catch (RuntimeException ex) {
            log.error("Message de litige illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }
        deliveryService.createReturnPickup(orderId, disputeId);
    }
}
