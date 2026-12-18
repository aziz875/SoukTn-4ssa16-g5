package tn.souktn.notification.messaging;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.notification.config.RabbitConfiguration;
import tn.souktn.notification.dto.CreateNotificationRequest;
import tn.souktn.notification.entity.NotificationChannel;
import tn.souktn.notification.service.NotificationService;
import tools.jackson.databind.json.JsonMapper;

/** Converts marketplace events into persisted in-app notifications. */
@Component
@RequiredArgsConstructor
public class ProjectEventListener {
    private static final Logger log = LoggerFactory.getLogger(ProjectEventListener.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final NotificationService notifications;

    @RabbitListener(queues = RabbitConfiguration.USER_REGISTERED_QUEUE)
    public void onUserRegistered(Message message) {
        handleMarketplace(message);
    }

    @RabbitListener(queues = RabbitConfiguration.MARKETPLACE_QUEUE)
    public void onMarketplaceEvent(Message message) {
        handleMarketplace(message);
    }

    @RabbitListener(queues = RabbitConfiguration.DELIVERY_QUEUE)
    public void onDeliveryEvent(Message message) {
        Map<?, ?> fields = read(message);
        if (fields == null) {
            return;
        }
        String orderIdText = value(fields, "orderId");
        if (orderIdText.isBlank()) {
            log.warn("Skipping delivery event without orderId");
            return;
        }

        Long orderId = Long.valueOf(orderIdText);
        String userId = value(fields, "userId");
        if (userId.isBlank()) {
            log.warn("Skipping delivery notification for order {} without userId", orderId);
            return;
        }
        String status = value(fields, "newStatus");
        create(userId, "Delivery update for order " + orderId,
                "Your delivery status is now " + status + ".", "/orders/" + orderId);
    }

    @RabbitListener(queues = RabbitConfiguration.DISPUTE_QUEUE)
    public void onDisputeEvent(Message message) {
        Map<?, ?> fields = read(message);
        if (fields == null) {
            return;
        }

        String event = value(fields, "event");
        String disputeId = value(fields, "disputeId");
        String customerId = value(fields, "customerId");
        String vendorId = value(fields, "vendorId");

        String text = disputeMessage(event, disputeId, fields);
        switch (event) {
            case "REMINDER" -> create(vendorId, "Dispute response requested", text,
                    "/api/disputes/" + disputeId);
            case "ESCALATED" -> create("0", "Dispute escalated", text,
                    "/api/disputes/" + disputeId);
            case "OPENED", "STATUS_CHANGED", "CLOSED", "REFUND_REQUESTED",
                    "REFUND_COMPLETED", "REFUND_FAILED" -> {
                if (customerId.isBlank() && vendorId.isBlank()) {
                    log.warn("Skipping dispute notification {} without recipient IDs", disputeId);
                    return;
                }
                create(customerId, "Dispute update", text, "/api/disputes/" + disputeId);
                create(vendorId, "Dispute update", text, "/api/disputes/" + disputeId);
            }
            default -> log.debug("Ignoring unsupported dispute event {}", event);
        }
    }

    private void handleMarketplace(Message message) {
        Map<?, ?> fields = read(message);
        if (fields == null) {
            return;
        }

        String event = value(fields, "event");
        String userId = value(fields, "userId");
        String orderId = value(fields, "orderId");
        String orderNumber = value(fields, "orderNumber");
        if (userId.isBlank()) {
            log.warn("Skipping marketplace event {} without userId", event);
            return;
        }

        switch (event) {
            case "USER_REGISTERED" -> create(userId, "Welcome to SoukTn",
                    "Your account has been created successfully.", "/profile");
            case "ORDER_CREATED" -> create(userId, "Order created",
                    "Your order " + (orderNumber.isBlank() ? orderId : orderNumber) + " was received.",
                    "/orders/" + orderId);
            case "ORDER_CANCELLED" -> create(userId, "Order cancelled",
                    "Your order " + orderId + " was cancelled.", "/orders/" + orderId);
            case "PAYMENT_COMPLETED" -> create(userId, "Payment completed",
                    "Payment for order " + orderId + " was completed.", "/orders/" + orderId);
            case "PAYMENT_FAILED" -> create(userId, "Payment failed",
                    "Payment for order " + orderId + " failed.", "/orders/" + orderId);
            default -> log.debug("Ignoring unsupported marketplace event {}", event);
        }
    }

    private void create(String recipientId, String title, String message, String actionUrl) {
        if (recipientId == null || recipientId.isBlank()) {
            log.warn("Skipping notification with no recipient (title: {})", title);
            return;
        }
        notifications.create(new CreateNotificationRequest(
                recipientId, title, message, actionUrl, NotificationChannel.IN_APP));
    }

    private static String disputeMessage(String event, String disputeId, Map<?, ?> fields) {
        return switch (event) {
            case "OPENED" -> "Dispute #" + disputeId + " was opened.";
            case "REMINDER" -> "A response is requested for dispute #" + disputeId + ".";
            case "ESCALATED" -> "Dispute #" + disputeId + " was escalated for review.";
            case "REFUND_REQUESTED" -> "A refund was requested for dispute #" + disputeId + ".";
            case "REFUND_COMPLETED" -> "The refund for dispute #" + disputeId + " was completed.";
            case "REFUND_FAILED" -> "The refund for dispute #" + disputeId + " failed: " + value(fields, "cause");
            default -> "Dispute #" + disputeId + " status changed to " + value(fields, "newStatus") + ".";
        };
    }

    private static Map<?, ?> read(Message message) {
        try {
            return JSON.readValue(new String(message.getBody(), StandardCharsets.UTF_8), Map.class);
        } catch (RuntimeException exception) {
            log.error("Ignoring unreadable RabbitMQ notification event: {}", exception.getMessage());
            return null;
        }
    }

    private static String value(Map<?, ?> fields, String key) {
        Object value = fields.get(key);
        return value == null ? "" : String.valueOf(value);
    }
}
