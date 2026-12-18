package org.example.productservice.messaging;

import org.example.productservice.config.MarketplaceRabbitConfig;
import org.example.productservice.entity.ProcessedEvent;
import org.example.productservice.repository.ProcessedEventRepository;
import org.example.productservice.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

/**
 * Consommateur RabbitMQ : payment.completed -> décrémente le stock de chaque ligne de la commande payée.
 *
 * Idempotent grâce à eventId (table processed_events). Le stock ne descend jamais sous 0 :
 * si deux clients achètent le dernier article en même temps (pas de réservation de stock), l'anomalie
 * est journalisée (risque accepté dans le rapport).
 */
@Component
public class PaymentCompletedListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentCompletedListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final ProductRepository products;
    private final ProcessedEventRepository processed;

    public PaymentCompletedListener(ProductRepository products, ProcessedEventRepository processed) {
        this.products = products;
        this.processed = processed;
    }

    @Transactional
    @RabbitListener(queues = MarketplaceRabbitConfig.PAYMENT_QUEUE)
    public void onPaymentCompleted(String message) {
        String eventId;
        Long orderId;
        List<?> items;
        try {
            Map<?, ?> f = JSON.readValue(message, Map.class);
            orderId = Long.valueOf(String.valueOf(f.get("orderId")));
            Object id = f.get("eventId");
            eventId = id == null ? "payment.completed:" + orderId : String.valueOf(id);
            items = f.get("items") instanceof List<?> l ? l : List.of();
        } catch (RuntimeException ex) {
            log.error("Message payment.completed illisible ignoré : {} ({})", message, ex.getMessage());
            return;
        }

        if (processed.existsById(eventId)) {
            log.info("Événement {} déjà traité : stock inchangé", eventId);
            return;
        }

        for (Object raw : items) {
            if (!(raw instanceof Map<?, ?> line)) {
                continue;
            }
            Long productId = Long.valueOf(String.valueOf(line.get("productId")));
            int quantity = Integer.parseInt(String.valueOf(line.get("quantity")));
            products.findById(productId).ifPresentOrElse(product -> {
                int before = product.getStockQuantity();
                if (quantity > before) {
                    log.warn("Stock insuffisant pour le produit {} (commande {}) : {} demandé(s), {} en stock -> 0",
                            productId, orderId, quantity, before);
                }
                product.setStockQuantity(Math.max(0, before - quantity));
                log.info("Produit {} : stock {} -> {}", productId, before, product.getStockQuantity());
            }, () -> log.warn("Produit {} introuvable (commande {}) : stock ignoré", productId, orderId));
        }
        processed.save(new ProcessedEvent(eventId));
    }
}
