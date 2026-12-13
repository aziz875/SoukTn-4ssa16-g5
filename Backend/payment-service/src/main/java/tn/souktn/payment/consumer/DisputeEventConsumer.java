package tn.souktn.payment.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.payment.config.RabbitMQConfig;
import tn.souktn.payment.service.PaymentHoldService;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Consommateur RabbitMQ (A1) : réagit aux événements publiés par le service dispute.
 *  OPENED                          -> gel du paiement de la commande
 *  STATUS_CHANGED vers RESOLVED ou REJECTED -> dégel du paiement
 * Message reçu : event=OPENED;disputeId=12;orderId=5;customerId=2;vendorId=2;oldStatus=;newStatus=OPEN;amount=50
 */
@Component
public class DisputeEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(DisputeEventConsumer.class);

    private final PaymentHoldService holdService;

    public DisputeEventConsumer(PaymentHoldService holdService) {
        this.holdService = holdService;
    }

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_DISPUTE_QUEUE)
    public void onDisputeEvent(String message) {
        try {
            Map<String, String> fields = parse(message);
            String event = fields.get("event");
            Long disputeId = Long.valueOf(fields.get("disputeId"));

            if ("OPENED".equals(event)) {
                holdService.freeze(disputeId, Long.valueOf(fields.get("orderId")));
            } else if ("STATUS_CHANGED".equals(event)) {
                String newStatus = fields.get("newStatus");
                if ("RESOLVED".equals(newStatus) || "REJECTED".equals(newStatus)) {
                    holdService.release(disputeId);
                }
            }
        } catch (RuntimeException ex) {
            // Message invalide : on l'ignore pour ne pas le redistribuer à l'infini
            log.error("Message de litige illisible ignoré : {} ({})", message, ex.getMessage());
        }
    }

    private Map<String, String> parse(String message) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String part : message.split(";")) {
            int idx = part.indexOf('=');
            if (idx > 0) {
                fields.put(part.substring(0, idx).trim(), part.substring(idx + 1).trim());
            }
        }
        return fields;
    }
}
