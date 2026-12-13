package tn.souktn.dispute.messaging;

import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeStatus;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Événement publié par Dispute. Le message envoyé à RabbitMQ est un simple texte :
 * event=OPENED;disputeId=12;orderId=5;customerId=2;vendorId=2;oldStatus=;newStatus=OPEN;amount=50
 */
public record DisputeEvent(String routingKey, Long disputeId, Long orderId, Long customerId, Long vendorId,
                           String oldStatus, String newStatus, BigDecimal amount) {

    public static DisputeEvent opened(Dispute d) {
        return new DisputeEvent(RabbitMQConfig.KEY_OPENED, d.getId(), d.getOrderId(), d.getCustomerId(),
                d.getVendorId(), null, d.getStatus().name(), d.getClaimedAmount());
    }

    public static DisputeEvent statusChanged(Dispute d, DisputeStatus oldStatus) {
        return new DisputeEvent(RabbitMQConfig.KEY_STATUS_CHANGED, d.getId(), d.getOrderId(), d.getCustomerId(),
                d.getVendorId(), oldStatus.name(), d.getStatus().name(), d.getClaimedAmount());
    }

    public String toMessage() {
        String event = RabbitMQConfig.KEY_OPENED.equals(routingKey) ? "OPENED" : "STATUS_CHANGED";
        return "event=" + event
                + ";disputeId=" + val(disputeId)
                + ";orderId=" + val(orderId)
                + ";customerId=" + val(customerId)
                + ";vendorId=" + val(vendorId)
                + ";oldStatus=" + val(oldStatus)
                + ";newStatus=" + val(newStatus)
                + ";amount=" + val(amount);
    }

    /** Lit un message "cle=valeur;cle=valeur" sous forme de Map. */
    public static Map<String, String> parse(String message) {
        Map<String, String> fields = new LinkedHashMap<>();
        for (String part : message.split(";")) {
            int idx = part.indexOf('=');
            if (idx > 0) {
                fields.put(part.substring(0, idx).trim(), part.substring(idx + 1).trim());
            }
        }
        return fields;
    }

    private static String val(Object value) {
        return value == null ? "" : value.toString();
    }
}
