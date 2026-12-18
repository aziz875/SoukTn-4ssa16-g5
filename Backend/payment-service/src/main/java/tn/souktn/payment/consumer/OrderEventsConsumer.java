package tn.souktn.payment.consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.payment.config.MarketplaceRabbitConfig;
import tn.souktn.payment.entity.Invoice;
import tn.souktn.payment.entity.InvoiceLine;
import tn.souktn.payment.entity.InvoiceStatus;
import tn.souktn.payment.entity.Payment;
import tn.souktn.payment.entity.PaymentStatus;
import tn.souktn.payment.repository.PaymentRepository;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Consommateur RabbitMQ : événements publiés par le service Order sur "marketplace.events".
 *  order.created   -> Payment PENDING + Invoice DRAFT (lignes et adresse copiées depuis le message)
 *  order.cancelled -> Payment CANCELLED + Invoice CANCELLED (seulement si le paiement est encore PENDING)
 *
 * Idempotent : un paiement existe au plus une fois par commande (orderId unique), et une annulation
 * rejouée ne change rien. Un message illisible est ignoré ; une erreur de base de données est relancée
 * (nouvelles tentatives puis Dead Letter Queue, voir spring.rabbitmq.listener dans application.yml).
 */
@Component
public class OrderEventsConsumer {

    private static final Logger log = LoggerFactory.getLogger(OrderEventsConsumer.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final PaymentRepository payments;

    public OrderEventsConsumer(PaymentRepository payments) {
        this.payments = payments;
    }

    @Transactional
    @RabbitListener(queues = MarketplaceRabbitConfig.CREATED_QUEUE)
    public void onOrderCreated(String message) {
        Long orderId;
        String userId;
        BigDecimal total;
        String address;
        List<?> items;
        try {
            Map<?, ?> f = JSON.readValue(message, Map.class);
            orderId = Long.valueOf(String.valueOf(f.get("orderId")));
            userId = String.valueOf(f.get("userId"));
            total = new BigDecimal(String.valueOf(f.get("totalAmount")));
            address = f.get("shippingAddress") == null ? null : String.valueOf(f.get("shippingAddress"));
            items = f.get("items") instanceof List<?> l ? l : List.of();
        } catch (RuntimeException ex) {
            log.error("Message order.created illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }

        if (payments.existsByOrderId(orderId)) {
            log.info("Paiement déjà créé pour la commande {} : message ignoré", orderId);
            return;
        }

        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber("INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        invoice.setStatus(InvoiceStatus.DRAFT);
        for (Object raw : items) {
            if (raw instanceof Map<?, ?> m) {
                InvoiceLine line = new InvoiceLine();
                line.setProductId(asLong(m.get("productId"), 0L));
                line.setShopId(asLong(m.get("shopId"), 0L));   // produit sans boutique : 0
                line.setProductName(String.valueOf(m.get("productName")));
                line.setUnitPrice(new BigDecimal(String.valueOf(m.get("unitPrice"))));
                line.setQuantity(Integer.parseInt(String.valueOf(m.get("quantity"))));
                invoice.getLines().add(line);
            }
        }

        Payment payment = new Payment();
        payment.setOrderId(orderId);
        payment.setUserId(userId);
        payment.setAmount(total);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setShippingAddress(address);
        payment.setInvoice(invoice);
        payments.save(payment);
        log.info("Commande {} -> paiement PENDING + facture DRAFT ({} ligne(s))", orderId, invoice.getLines().size());
    }

    @Transactional
    @RabbitListener(queues = MarketplaceRabbitConfig.CANCELLED_QUEUE)
    public void onOrderCancelled(String message) {
        Long orderId;
        try {
            Map<?, ?> f = JSON.readValue(message, Map.class);
            orderId = Long.valueOf(String.valueOf(f.get("orderId")));
        } catch (RuntimeException ex) {
            log.error("Message order.cancelled illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }

        Payment payment = payments.findByOrderId(orderId).orElse(null);
        if (payment == null) {
            log.info("Commande {} annulée : aucun paiement à annuler", orderId);
            return;
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {
            // Déjà encaissé, échoué ou annulé : rien à faire ici (un remboursement passe par le litige)
            log.warn("Commande {} annulée mais le paiement est {} : inchangé", orderId, payment.getStatus());
            return;
        }
        payment.setStatus(PaymentStatus.CANCELLED);
        if (payment.getInvoice() != null) {
            payment.getInvoice().setStatus(InvoiceStatus.CANCELLED);
        }
        log.info("Commande {} annulée -> paiement CANCELLED + facture CANCELLED", orderId);
    }

    private static Long asLong(Object value, long fallback) {
        return value == null ? fallback : Long.valueOf(String.valueOf(value));
    }
}
