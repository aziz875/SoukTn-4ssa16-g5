package tn.souktn.dispute.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.dispute.service.DisputeService;

import java.util.Map;

/**
 * Réponses de payment à la saga de remboursement, et blocage d'un vendeur par le service user.
 * Un message illisible est ignoré ; une erreur de traitement est relancée (nouvelles tentatives).
 */
@Component
public class SagaListeners {

    private static final Logger log = LoggerFactory.getLogger(SagaListeners.class);

    private final DisputeService service;

    public SagaListeners(DisputeService service) {
        this.service = service;
    }

    /** {"event":"REFUND_COMPLETED","disputeId":1,"refundId":7} ou {"event":"REFUND_FAILED","disputeId":1,"cause":".."} */
    @RabbitListener(queues = RabbitMQConfig.REFUND_REPLY_QUEUE)
    public void onRefundReply(String message) {
        Map<String, String> f;
        Long disputeId;
        Long refundId = null;
        try {
            f = DisputeEvent.parse(message);
            disputeId = Long.valueOf(f.get("disputeId"));
            if ("REFUND_COMPLETED".equals(f.get("event"))) {
                refundId = Long.valueOf(f.get("refundId"));
            }
        } catch (RuntimeException ex) {
            log.error("Réponse de remboursement illisible ignorée : {} ({})", message, ex.getMessage());
            return;
        }
        if (refundId != null) {
            service.completeRefund(disputeId, refundId);
        } else {
            service.failRefund(disputeId, f.get("cause"));
        }
    }

    /** {"vendorId":5} */
    @RabbitListener(queues = RabbitMQConfig.VENDOR_QUEUE)
    public void onVendorBlocked(String message) {
        Long vendorId;
        try {
            vendorId = Long.valueOf(DisputeEvent.parse(message).get("vendorId"));
        } catch (RuntimeException ex) {
            log.error("Message vendeur illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }
        log.info("Vendeur {} bloqué : {} litige(s) escaladé(s)", vendorId, service.escalateVendor(vendorId));
    }
}
