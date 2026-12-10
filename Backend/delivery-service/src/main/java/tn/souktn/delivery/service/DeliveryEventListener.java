package tn.souktn.delivery.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tn.souktn.delivery.dto.DeliveryEvent;

@Component
public class DeliveryEventListener {

    private static final Logger log = LoggerFactory.getLogger(DeliveryEventListener.class);

    @RabbitListener(queues = "souktn.delivery.created")
    public void onCreated(DeliveryEvent event) {
        log.info("Async delivery.created received: delivery={}, order={}",
                event.deliveryId(), event.orderId());
    }

    @RabbitListener(queues = "souktn.delivery.assigned")
    public void onAssigned(DeliveryEvent event) {
        log.info("Async delivery.assigned received: delivery={}, driver={}",
                event.deliveryId(), event.driverId());
    }

    @RabbitListener(queues = "souktn.delivery.status")
    public void onStatusChange(DeliveryEvent event) {
        log.info("Async delivery status received: delivery={}, status={}",
                event.deliveryId(), event.status());
    }
}
