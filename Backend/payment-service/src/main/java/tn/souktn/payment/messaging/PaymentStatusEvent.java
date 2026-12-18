package tn.souktn.payment.messaging;

import tn.souktn.payment.entity.InvoiceLine;
import tn.souktn.payment.entity.Payment;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Événement publié par Payment sur l'exchange "marketplace.events" (topic) :
 *   payment.completed -> order (CONFIRMED), catalog (stock), delivery (création de la livraison), notification
 *   payment.failed    -> order (CANCELLED), notification
 *
 * Message JSON : {"event":"PAYMENT_COMPLETED","eventId":"..","paymentId":1,"orderId":6,"userId":"..",
 *   "amount":149.9,"shippingAddress":"..","failureReason":null,"items":[{"productId":55,...}]}
 * Tout ce dont les consommateurs ont besoin est dans le message : aucun appel synchrone vers Order.
 */
public record PaymentStatusEvent(String routingKey, String event, String eventId, Long paymentId, Long orderId,
                                 String userId, BigDecimal amount, String shippingAddress, String failureReason,
                                 List<Line> items) {

    public record Line(Long productId, String productName, Long shopId, BigDecimal unitPrice, int quantity) {
    }

    public static final String KEY_COMPLETED = "payment.completed";
    public static final String KEY_FAILED = "payment.failed";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    public static PaymentStatusEvent completed(Payment payment) {
        return of(KEY_COMPLETED, "PAYMENT_COMPLETED", payment);
    }

    public static PaymentStatusEvent failed(Payment payment) {
        return of(KEY_FAILED, "PAYMENT_FAILED", payment);
    }

    private static PaymentStatusEvent of(String key, String event, Payment payment) {
        List<Line> lines = new ArrayList<>();
        if (payment.getInvoice() != null) {
            for (InvoiceLine l : payment.getInvoice().getLines()) {
                lines.add(new Line(l.getProductId(), l.getProductName(), l.getShopId(), l.getUnitPrice(),
                        l.getQuantity()));
            }
        }
        return new PaymentStatusEvent(key, event, UUID.randomUUID().toString(), payment.getId(),
                payment.getOrderId(), payment.getUserId(), payment.getAmount(), payment.getShippingAddress(),
                payment.getFailureReason(), lines);
    }

    public String toMessage() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event", event);
        body.put("eventId", eventId);
        body.put("paymentId", paymentId);
        body.put("orderId", orderId);
        body.put("userId", userId);
        body.put("amount", amount);
        body.put("shippingAddress", shippingAddress);
        body.put("failureReason", failureReason);
        body.put("items", items);
        return JSON.writeValueAsString(body);
    }
}
