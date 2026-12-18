package tn.souktn.dispute.messaging;

import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeStatus;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Événement publié par Dispute. Le message envoyé à RabbitMQ est un objet JSON :
 * {"event":"OPENED","disputeId":12,"orderId":5,"customerId":"user-uuid","vendorId":2,"newStatus":"OPEN","amount":50,...}
 *
 * eventId (UUID) identifie l'événement : les consommateurs s'en servent pour ignorer un message reçu deux fois.
 */
public record DisputeEvent(String routingKey, String event, Long disputeId, Long orderId, String customerId,
                           Long vendorId, Long orderItemId, String reasonType, String oldStatus, String newStatus,
                           BigDecimal amount, String reason, String eventId) {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static DisputeEvent opened(Dispute d) {
        return of(RabbitMQConfig.KEY_OPENED, "OPENED", d, null);
    }

    public static DisputeEvent statusChanged(Dispute d, DisputeStatus oldStatus) {
        return of(RabbitMQConfig.KEY_STATUS_CHANGED, "STATUS_CHANGED", d, oldStatus);
    }

    /** Rappel envoyé au vendeur : le litige va bientôt être escaladé s'il ne répond pas. */
    public static DisputeEvent reminder(Dispute d) {
        return of(RabbitMQConfig.KEY_REMINDER, "REMINDER", d, null);
    }

    /** Litige escaladé : va dans la file de l'administrateur. */
    public static DisputeEvent escalated(Dispute d) {
        return of(RabbitMQConfig.KEY_ESCALATED, "ESCALATED", d, null);
    }

    /** Litige clôturé (RESOLVED ou REJECTED) : lu par order (retour), delivery (enlèvement) et user (réputation). */
    public static DisputeEvent closed(Dispute d) {
        return of(RabbitMQConfig.KEY_CLOSED, "CLOSED", d, null);
    }

    /** Demande de remboursement envoyée à payment (saga). */
    public static DisputeEvent refundRequested(Dispute d) {
        return of(RabbitMQConfig.KEY_REFUND_REQUESTED, "REFUND_REQUESTED", d, null);
    }

    private static DisputeEvent of(String key, String event, Dispute d, DisputeStatus oldStatus) {
        return new DisputeEvent(key, event, d.getId(), d.getOrderId(), d.getCustomerId(), d.getVendorId(),
                d.getOrderItemId(), d.getReasonType() == null ? null : d.getReasonType().name(),
                oldStatus == null ? null : oldStatus.name(), d.getStatus().name(), d.getClaimedAmount(),
                d.getReason(), UUID.randomUUID().toString());
    }

    public String toMessage() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event", event);
        body.put("disputeId", disputeId);
        body.put("orderId", orderId);
        body.put("customerId", customerId);
        body.put("vendorId", vendorId);
        body.put("orderItemId", orderItemId);
        body.put("reasonType", reasonType);
        body.put("oldStatus", oldStatus);
        body.put("newStatus", newStatus);
        body.put("amount", amount);
        body.put("reason", reason);
        body.put("eventId", eventId);
        return JSON.writeValueAsString(body);
    }

    /** Lit un message JSON sous forme de Map (les valeurs absentes ou nulles deviennent ""). */
    public static Map<String, String> parse(String message) {
        Map<?, ?> raw = JSON.readValue(message, Map.class);
        Map<String, String> fields = new LinkedHashMap<>();
        raw.forEach((key, value) -> fields.put(String.valueOf(key), value == null ? "" : String.valueOf(value)));
        return fields;
    }
}
