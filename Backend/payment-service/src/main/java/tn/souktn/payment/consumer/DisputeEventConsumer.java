package tn.souktn.payment.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tn.souktn.payment.config.RabbitMQConfig;
import tn.souktn.payment.service.PaymentHoldService;
import tn.souktn.payment.service.RefundSagaService;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Consommateur RabbitMQ (A1) : réagit aux événements publiés par le service dispute (JSON).
 *  OPENED                                    -> gel du paiement de la commande
 *  STATUS_CHANGED vers RESOLVED ou REJECTED  -> dégel du paiement
 *  refund.requested                          -> remboursement, puis réponse refund.completed / refund.failed
 */
@Component
public class DisputeEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(DisputeEventConsumer.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final PaymentHoldService holdService;
    private final RefundSagaService refundSaga;
    private final RabbitTemplate rabbitTemplate;

    public DisputeEventConsumer(PaymentHoldService holdService, RefundSagaService refundSaga,
                                RabbitTemplate rabbitTemplate) {
        this.holdService = holdService;
        this.refundSaga = refundSaga;
        this.rabbitTemplate = rabbitTemplate;
    }

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_DISPUTE_QUEUE)
    public void onDisputeEvent(String message) {
        try {
            Map<?, ?> fields = JSON.readValue(message, Map.class);
            Object event = fields.get("event");
            Long disputeId = Long.valueOf(String.valueOf(fields.get("disputeId")));

            if ("OPENED".equals(event)) {
                holdService.freeze(disputeId, Long.valueOf(String.valueOf(fields.get("orderId"))));
            } else if ("STATUS_CHANGED".equals(event)) {
                Object newStatus = fields.get("newStatus");
                if ("RESOLVED".equals(newStatus) || "REJECTED".equals(newStatus)) {
                    holdService.release(disputeId);
                }
            }
        } catch (RuntimeException ex) {
            // Message invalide : on l'ignore pour ne pas le redistribuer à l'infini
            log.error("Message de litige illisible ignoré : {} ({})", message, ex.getMessage());
        }
    }

    @RabbitListener(queues = RabbitMQConfig.PAYMENT_REFUND_QUEUE)
    public void onRefundRequested(String message) {
        Long disputeId;
        Long orderId;
        BigDecimal amount;
        Object reason;
        try {
            Map<?, ?> fields = JSON.readValue(message, Map.class);
            disputeId = Long.valueOf(String.valueOf(fields.get("disputeId")));
            orderId = Long.valueOf(String.valueOf(fields.get("orderId")));
            amount = new BigDecimal(String.valueOf(fields.get("amount")));
            reason = fields.get("reason");
        } catch (RuntimeException ex) {
            log.error("Demande de remboursement illisible ignorée : {} ({})", message, ex.getMessage());
            return;
        }

        // La transaction est validée au retour de refund() : la réponse part ensuite
        RefundSagaService.Outcome outcome = refundSaga.refund(disputeId, orderId, amount,
                "Litige #" + disputeId + " : " + reason);
        boolean success = outcome.refundId() != null;

        Map<String, Object> reply = new LinkedHashMap<>();
        reply.put("event", success ? "REFUND_COMPLETED" : "REFUND_FAILED");
        reply.put("disputeId", disputeId);
        reply.put("refundId", outcome.refundId());
        reply.put("cause", outcome.cause());
        rabbitTemplate.convertAndSend(RabbitMQConfig.EXCHANGE,
                success ? RabbitMQConfig.KEY_REFUND_COMPLETED : RabbitMQConfig.KEY_REFUND_FAILED,
                JSON.writeValueAsString(reply));
    }
}
