package tn.souktn.delivery.service;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.delivery.entity.Delivery;
import tn.souktn.delivery.entity.DeliveryStatus;
import tn.souktn.delivery.entity.DeliveryTrackingEvent;
import tn.souktn.delivery.entity.Driver;
import tn.souktn.delivery.exception.ResourceNotFoundException;
import tn.souktn.delivery.messaging.DeliveryStatusChangedEvent;
import tn.souktn.delivery.repository.DeliveryRepository;
import tn.souktn.delivery.repository.DeliveryTrackingEventRepository;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class DeliveryService {

    private final DeliveryRepository deliveryRepository;
    private final DeliveryTrackingEventRepository trackingEventRepository;
    private final DriverService driverService;
    private final ApplicationEventPublisher events;

    public DeliveryService(DeliveryRepository deliveryRepository,
                           DeliveryTrackingEventRepository trackingEventRepository,
                           DriverService driverService,
                           ApplicationEventPublisher events) {
        this.deliveryRepository = deliveryRepository;
        this.trackingEventRepository = trackingEventRepository;
        this.driverService = driverService;
        this.events = events;
    }

    /** Enlèvement du retour, à la même adresse que la livraison d'origine. Une seule fois par litige. */
    public void createReturnPickup(Long orderId, Long disputeId) {
        List<Delivery> deliveries = deliveryRepository.findByOrderId(orderId);
        if (deliveries.stream().anyMatch(d -> disputeId.equals(d.getReturnForDisputeId()))) {
            return;
        }
        Delivery original = deliveries.stream()
                .filter(d -> d.getReturnForDisputeId() == null)
                .reduce((first, second) -> second)
                .orElse(null);
        if (original == null) {
            return;
        }
        Delivery pickup = new Delivery();
        pickup.setOrderId(orderId);
        pickup.setUserId(original.getUserId());
        pickup.setReturnForDisputeId(disputeId);
        pickup.setCustomerName(original.getCustomerName());
        pickup.setCustomerPhone(original.getCustomerPhone());
        pickup.setShippingAddress(original.getShippingAddress());
        pickup.setCity(original.getCity());
        pickup.addTrackingEvent(new DeliveryTrackingEvent(
                DeliveryStatus.PENDING, original.getCity(), "Return pickup for dispute #" + disputeId));
        deliveryRepository.save(pickup);
    }

    public Delivery createDelivery(Delivery delivery) {
        delivery.setReturnForDisputeId(null);
        delivery.setStatus(DeliveryStatus.PENDING);
        delivery.addTrackingEvent(new DeliveryTrackingEvent(
                DeliveryStatus.PENDING,
                delivery.getCity(),
                "Delivery request created"
        ));
        return deliveryRepository.save(delivery);
    }

    @Transactional(readOnly = true)
    public List<Delivery> getAllDeliveries() {
        return deliveryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Delivery getDeliveryById(Long id) {
        return deliveryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery not found with id: " + id));
    }

    @Transactional(readOnly = true)
    public Delivery getByTrackingNumber(String trackingNumber) {
        return deliveryRepository.findByTrackingNumber(trackingNumber)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery not found with tracking number: " + trackingNumber));
    }

    @Transactional(readOnly = true)
    public List<Delivery> getDeliveriesByOrderId(Long orderId) {
        return deliveryRepository.findByOrderId(orderId);
    }

    @Transactional(readOnly = true)
    public List<Delivery> getDeliveriesByDriverId(Long driverId) {
        return deliveryRepository.findByDriverId(driverId);
    }

    public Delivery updateDelivery(Long id, Delivery updated) {
        Delivery existing = getDeliveryById(id);
        existing.setCustomerName(updated.getCustomerName());
        existing.setCustomerPhone(updated.getCustomerPhone());
        existing.setShippingAddress(updated.getShippingAddress());
        existing.setCity(updated.getCity());
        existing.setEstimatedDeliveryDate(updated.getEstimatedDeliveryDate());
        return deliveryRepository.save(existing);
    }

    public Delivery assignDriver(Long deliveryId, Long driverId) {
        Delivery delivery = getDeliveryById(deliveryId);
        Driver driver = driverService.getDriverById(driverId);

        delivery.setDriver(driver);
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.addTrackingEvent(new DeliveryTrackingEvent(
                DeliveryStatus.ASSIGNED,
                delivery.getCity(),
                "Assigned to driver: " + driver.getFullName()
        ));
        return deliveryRepository.save(delivery);
    }

    public Delivery updateStatus(Long deliveryId, DeliveryStatus newStatus, String location, String notes) {
        Delivery delivery = getDeliveryById(deliveryId);
        DeliveryStatus oldStatus = delivery.getStatus();
        delivery.setStatus(newStatus);
        if (newStatus == DeliveryStatus.DELIVERED) {
            delivery.setDeliveredAt(LocalDateTime.now());
        }
        delivery.addTrackingEvent(new DeliveryTrackingEvent(
                newStatus,
                (location != null && !location.isBlank()) ? location : delivery.getCity(),
                notes
        ));
        Delivery saved = deliveryRepository.save(delivery);

        // Message RabbitMQ envoyé après le commit : dispute réagit (litiges "non reçu" à vérifier ou prioritaires)
        if (oldStatus != newStatus) {
            events.publishEvent(DeliveryStatusChangedEvent.of(saved, oldStatus));
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<DeliveryTrackingEvent> getTrackingHistory(Long deliveryId) {
        getDeliveryById(deliveryId);
        return trackingEventRepository.findByDeliveryIdOrderByEventTimeAsc(deliveryId);
    }

    public void deleteDelivery(Long id) {
        Delivery existing = getDeliveryById(id);
        deliveryRepository.delete(existing);
    }
}
