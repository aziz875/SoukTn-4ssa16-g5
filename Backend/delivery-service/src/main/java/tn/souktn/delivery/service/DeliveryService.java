package tn.souktn.delivery.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.delivery.client.PaymentClient;
import tn.souktn.delivery.client.OrderClient;
import tn.souktn.delivery.dto.DeliveryDetailsResponse;
import tn.souktn.delivery.dto.PaymentDto;
import tn.souktn.delivery.entity.Delivery;
import tn.souktn.delivery.entity.DeliveryStatus;
import tn.souktn.delivery.entity.DeliveryTrackingEvent;
import tn.souktn.delivery.entity.Driver;
import tn.souktn.delivery.exception.ConflictException;
import tn.souktn.delivery.exception.ResourceNotFoundException;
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
    private final PaymentClient paymentClient;
    private final OrderClient orderClient;
    private final DeliveryEventPublisher eventPublisher;

    public DeliveryService(DeliveryRepository deliveryRepository,
                           DeliveryTrackingEventRepository trackingEventRepository,
                           DriverService driverService,
                           PaymentClient paymentClient,
                           OrderClient orderClient,
                           DeliveryEventPublisher eventPublisher) {
        this.deliveryRepository = deliveryRepository;
        this.trackingEventRepository = trackingEventRepository;
        this.driverService = driverService;
        this.paymentClient = paymentClient;
        this.orderClient = orderClient;
        this.eventPublisher = eventPublisher;
    }

    public Delivery createDelivery(Delivery delivery) {
        if (deliveryRepository.existsByOrderId(delivery.getOrderId())) {
            throw new ConflictException("A delivery already exists for orderId: " + delivery.getOrderId());
        }
        PaymentDto payment = paymentClient.findByOrderId(delivery.getOrderId());
        if ("FAILED".equalsIgnoreCase(payment.status()) || "CANCELLED".equalsIgnoreCase(payment.status())) {
            throw new ConflictException("Cannot create delivery for order " + delivery.getOrderId()
                    + " because payment status is " + payment.status());
        }
        delivery.setId(null);
        delivery.setStatus(DeliveryStatus.PENDING);
        delivery.addTrackingEvent(new DeliveryTrackingEvent(
                DeliveryStatus.PENDING,
                delivery.getCity(),
                "Delivery request created"
        ));
        Delivery saved = deliveryRepository.save(delivery);
        eventPublisher.publishCreated(saved.getId(), saved.getOrderId());
        return saved;
    }

    public Delivery createValidatedDelivery(Delivery delivery) {
        orderClient.findById(delivery.getOrderId());
        PaymentDto payment = paymentClient.findByOrderId(delivery.getOrderId());
        if (!"COMPLETED".equalsIgnoreCase(payment.status())) {
            throw new ConflictException("Cannot dispatch order " + delivery.getOrderId()
                    + ": payment status is " + payment.status());
        }
        return createDelivery(delivery);
    }

    public Delivery assignValidatedDriver(Long deliveryId, Long driverId) {
        Delivery delivery = getDeliveryById(deliveryId);
        orderClient.findById(delivery.getOrderId());
        PaymentDto payment = paymentClient.findByOrderId(delivery.getOrderId());
        if (!"COMPLETED".equalsIgnoreCase(payment.status())) {
            throw new ConflictException("Cannot assign driver: payment is " + payment.status());
        }
        return assignDriver(deliveryId, driverId);
    }

    @Transactional(readOnly = true)
    public DeliveryDetailsResponse getDeliveryDetails(Long id) {
        Delivery delivery = getDeliveryById(id);
        PaymentDto payment = paymentClient.findByOrderId(delivery.getOrderId());
        return new DeliveryDetailsResponse(delivery, payment);
    }

    @Transactional(readOnly = true)
    public PaymentDto getPaymentForOrder(Long orderId) {
        return paymentClient.findByOrderId(orderId);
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
        Delivery saved = deliveryRepository.save(delivery);
        eventPublisher.publishAssigned(saved.getId(), saved.getOrderId(), driver.getId());
        return saved;
    }

    public Delivery updateStatus(Long deliveryId, DeliveryStatus newStatus, String location, String notes) {
        Delivery delivery = getDeliveryById(deliveryId);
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
        Long driverId = saved.getDriver() == null ? null : saved.getDriver().getId();
        eventPublisher.publishStatus(saved.getId(), saved.getOrderId(), driverId, saved.getStatus().name());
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
