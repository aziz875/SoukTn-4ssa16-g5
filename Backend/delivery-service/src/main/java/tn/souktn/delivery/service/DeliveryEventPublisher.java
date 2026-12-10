package tn.souktn.delivery.service;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import tn.souktn.delivery.dto.DeliveryEvent;

import java.time.LocalDateTime;

import static tn.souktn.delivery.config.RabbitMQConfig.EXCHANGE;

@Service
public class DeliveryEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    public DeliveryEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishCreated(Long deliveryId, Long orderId) {
        publish("delivery.created", "CREATED", deliveryId, orderId, null);
    }

    public void publishAssigned(Long deliveryId, Long orderId, Long driverId) {
        publish("delivery.assigned", "ASSIGNED", deliveryId, orderId, driverId);
    }

    public void publishStatus(Long deliveryId, Long orderId, Long driverId, String status) {
        publish("delivery.status." + status.toLowerCase(), status, deliveryId, orderId, driverId);
    }

    private void publish(String routingKey, String eventType, Long deliveryId,
                         Long orderId, Long driverId) {
        DeliveryEvent event = new DeliveryEvent(
                eventType,
                deliveryId,
                orderId,
                driverId,
                eventType,
                LocalDateTime.now()
        );
        rabbitTemplate.convertAndSend(EXCHANGE, routingKey, event);
    }
}
