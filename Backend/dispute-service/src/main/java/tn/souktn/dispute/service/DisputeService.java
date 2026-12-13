package tn.souktn.dispute.service;

import feign.FeignException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.dispute.client.DeliveryClient;
import tn.souktn.dispute.client.DeliveryDto;
import tn.souktn.dispute.client.OrderClient;
import tn.souktn.dispute.client.OrderDto;
import tn.souktn.dispute.client.PaymentClient;
import tn.souktn.dispute.client.PaymentDto;
import tn.souktn.dispute.client.RefundDto;
import tn.souktn.dispute.client.RefundRequest;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeNotification;
import tn.souktn.dispute.entity.DisputePriority;
import tn.souktn.dispute.entity.DisputeReasonType;
import tn.souktn.dispute.entity.DisputeStatus;
import tn.souktn.dispute.exception.BusinessRuleException;
import tn.souktn.dispute.exception.DisputeNotFoundException;
import tn.souktn.dispute.exception.InvalidClaimedAmountException;
import tn.souktn.dispute.exception.OrderNotFoundException;
import tn.souktn.dispute.exception.OrderServiceUnavailableException;
import tn.souktn.dispute.exception.RemoteServiceUnavailableException;
import tn.souktn.dispute.messaging.DisputeEvent;
import tn.souktn.dispute.repository.DisputeNotificationRepository;
import tn.souktn.dispute.repository.DisputeRepository;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class DisputeService {

    private final DisputeRepository repository;
    private final DisputeNotificationRepository notifications;
    private final OrderClient orderClient;
    private final DeliveryClient deliveryClient;
    private final PaymentClient paymentClient;
    private final ApplicationEventPublisher events;
    private final long maxDaysAfterOrder;
    private final Duration escalationThreshold;

    public DisputeService(DisputeRepository repository,
                          DisputeNotificationRepository notifications,
                          OrderClient orderClient,
                          DeliveryClient deliveryClient,
                          PaymentClient paymentClient,
                          ApplicationEventPublisher events,
                          @Value("${dispute.eligibility.max-days-after-order:14}") long maxDaysAfterOrder,
                          @Value("${dispute.escalation.threshold:P3D}") Duration escalationThreshold) {
        this.repository = repository;
        this.notifications = notifications;
        this.orderClient = orderClient;
        this.deliveryClient = deliveryClient;
        this.paymentClient = paymentClient;
        this.events = events;
        this.maxDaysAfterOrder = maxDaysAfterOrder;
        this.escalationThreshold = escalationThreshold;
    }

    // ------------------------------------------------------------------
    // Création : S1 + S2 (service order) et S3 (service delivery)
    // ------------------------------------------------------------------
    public Dispute create(Dispute dispute) {
        requireReasonType(dispute.getReasonType());

        OrderDto order = fetchOrder(dispute.getOrderId());                         // appel Order
        checkOrderEligible(order);                                                 // S1
        dispute.setClaimedAmount(resolveClaimedAmount(dispute.getClaimedAmount(), order)); // S2
        checkReasonMatchesDelivery(dispute.getOrderId(), dispute.getReasonType()); // S3 : appel Delivery

        dispute.setId(null); // l'id est toujours généré par la base
        dispute.setStatus(DisputeStatus.OPEN);
        dispute.setPriority(DisputePriority.NORMAL);
        dispute.setRefundId(null);
        Dispute saved = repository.save(dispute);

        events.publishEvent(DisputeEvent.opened(saved)); // A1 + A2 : message RabbitMQ après le commit
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Dispute> findAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public Dispute findById(Long id) {
        return repository.findById(id).orElseThrow(() -> new DisputeNotFoundException(id));
    }

    @Transactional(readOnly = true)
    public List<DisputeNotification> findNotifications(Long id) {
        findById(id);
        return notifications.findByDisputeIdOrderByIdAsc(id);
    }

    public Dispute update(Long id, Dispute data) {
        Dispute existing = findById(id);
        DisputeStatus oldStatus = existing.getStatus();

        if (data.getStatus() == DisputeStatus.RESOLVED && oldStatus != DisputeStatus.RESOLVED) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Pour résoudre un litige, utilisez POST /api/disputes/" + id + "/resolve?accepted=true");
        }

        boolean orderChanged = !existing.getOrderId().equals(data.getOrderId());
        DisputeReasonType newType = data.getReasonType() != null ? data.getReasonType() : existing.getReasonType();
        boolean typeChanged = newType != null && newType != existing.getReasonType();

        // On ne rappelle les autres services que si la commande, le montant ou le motif change
        if (orderChanged || data.getClaimedAmount() != null) {
            OrderDto order = fetchOrder(data.getOrderId());
            if (orderChanged) {
                checkOrderEligible(order);
            }
            existing.setClaimedAmount(resolveClaimedAmount(data.getClaimedAmount(), order));
        }
        if (orderChanged || typeChanged) {
            requireReasonType(newType);
            checkReasonMatchesDelivery(data.getOrderId(), newType);
        }

        existing.setOrderId(data.getOrderId());
        existing.setCustomerId(data.getCustomerId());
        existing.setVendorId(data.getVendorId());
        existing.setReason(data.getReason());
        existing.setDescription(data.getDescription());
        existing.setReasonType(newType);
        if (data.getStatus() != null) {
            existing.setStatus(data.getStatus());
        }
        Dispute saved = repository.save(existing);

        if (saved.getStatus() != oldStatus) {
            events.publishEvent(DisputeEvent.statusChanged(saved, oldStatus));
        }
        return saved;
    }

    public void delete(Long id) {
        Dispute existing = findById(id);
        repository.delete(existing);
    }

    // ------------------------------------------------------------------
    // S4 : résolution avec remboursement (services order + payment)
    // ------------------------------------------------------------------
    public Dispute resolve(Long id, boolean accepted) {
        Dispute dispute = findById(id);
        DisputeStatus oldStatus = dispute.getStatus();
        if (oldStatus == DisputeStatus.RESOLVED || oldStatus == DisputeStatus.REJECTED) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Le litige est déjà clôturé (" + oldStatus + ")");
        }

        if (!accepted) {
            dispute.setStatus(DisputeStatus.REJECTED);
            return saveAndPublish(dispute, oldStatus);
        }

        OrderDto order = fetchOrder(dispute.getOrderId());                // appel Order : total de la commande
        PaymentDto payment = fetchPayment(dispute.getOrderId());          // appel Payment : paiement de la commande

        if (!Set.of("COMPLETED", "PARTIALLY_REFUNDED").contains(payment.status())) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Remboursement impossible : le paiement n'est pas encaissé (statut " + payment.status() + ")");
        }

        BigDecimal amount = dispute.getClaimedAmount() != null ? dispute.getClaimedAmount() : order.totalAmount();
        if (amount == null || payment.amount() == null) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Montant du remboursement introuvable");
        }
        if (amount.compareTo(payment.amount()) > 0) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Le remboursement ("
                    + amount.stripTrailingZeros().toPlainString() + ") dépasse le montant payé ("
                    + payment.amount().stripTrailingZeros().toPlainString() + ")");
        }

        boolean alreadyRefunded = fetchRefunds(id).stream().anyMatch(r -> !"FAILED".equals(r.status()));
        if (alreadyRefunded) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Un remboursement existe déjà pour ce litige");
        }

        RefundDto refund = createRefund(new RefundRequest(id, amount, "Litige #" + id + " : " + dispute.getReason()));

        dispute.setRefundId(refund.id());
        dispute.setClaimedAmount(amount);
        dispute.setStatus(DisputeStatus.RESOLVED);
        return saveAndPublish(dispute, oldStatus);
    }

    // ------------------------------------------------------------------
    // A3 : escalade automatique des litiges restés OPEN trop longtemps
    // ------------------------------------------------------------------
    public int escalateOverdue() {
        LocalDateTime limit = LocalDateTime.now().minus(escalationThreshold);
        List<Dispute> overdue = repository.findByStatusAndCreatedAtBefore(DisputeStatus.OPEN, limit);
        for (Dispute dispute : overdue) {
            DisputeStatus oldStatus = dispute.getStatus();
            dispute.setStatus(DisputeStatus.ESCALATED);
            dispute.setPriority(DisputePriority.HIGH);
            repository.save(dispute);
            events.publishEvent(DisputeEvent.statusChanged(dispute, oldStatus));
        }
        return overdue.size();
    }

    // ------------------------------------------------------------------
    // Règles métier
    // ------------------------------------------------------------------

    private void requireReasonType(DisputeReasonType type) {
        if (type == null) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST,
                    "reasonType est obligatoire (NOT_RECEIVED ou DEFECTIVE)");
        }
    }

    /** S1 : pas de litige sur une commande PENDING ou CANCELLED, ni au-delà du délai de contestation. */
    private void checkOrderEligible(OrderDto order) {
        String status = order.status();
        if ("PENDING".equals(status) || "CANCELLED".equals(status)) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Litige impossible : la commande est " + status);
        }
        if (order.createdAt() != null
                && order.createdAt().isBefore(LocalDateTime.now().minusDays(maxDaysAfterOrder))) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Litige impossible : la commande date de plus de " + maxDaysAfterOrder + " jours");
        }
    }

    /** S2 : montant absent = total de la commande ; montant présent = au plus le total. */
    private BigDecimal resolveClaimedAmount(BigDecimal claimed, OrderDto order) {
        BigDecimal total = order.totalAmount();
        if (total == null) {
            throw new OrderServiceUnavailableException(
                    new IllegalStateException("Le service order n'a pas renvoyé le total de la commande"));
        }
        if (claimed == null) {
            return total;
        }
        if (claimed.compareTo(total) > 0) {
            throw new InvalidClaimedAmountException(claimed, total);
        }
        return claimed;
    }

    /** S3 : colis non livré = seul NOT_RECEIVED ; colis livré = seul DEFECTIVE. */
    private void checkReasonMatchesDelivery(Long orderId, DisputeReasonType type) {
        List<DeliveryDto> deliveries = fetchDeliveries(orderId);
        if (deliveries.isEmpty()) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Litige impossible : aucune livraison enregistrée pour la commande " + orderId);
        }
        DeliveryDto latest = deliveries.stream()
                .max(Comparator.comparing(DeliveryDto::id))
                .orElseThrow();
        boolean delivered = "DELIVERED".equals(latest.status());

        if (delivered && type != DisputeReasonType.DEFECTIVE) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Colis déjà livré : seul le motif DEFECTIVE est accepté");
        }
        if (!delivered && type != DisputeReasonType.NOT_RECEIVED) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Colis non livré (livraison " + latest.status() + ") : seul le motif NOT_RECEIVED est accepté");
        }
    }

    private Dispute saveAndPublish(Dispute dispute, DisputeStatus oldStatus) {
        Dispute saved = repository.save(dispute);
        events.publishEvent(DisputeEvent.statusChanged(saved, oldStatus));
        return saved;
    }

    // ------------------------------------------------------------------
    // Appels synchrones vers les autres microservices (OpenFeign + Eureka)
    // ------------------------------------------------------------------

    private OrderDto fetchOrder(Long orderId) {
        try {
            return orderClient.findById(orderId);
        } catch (FeignException.NotFound ex) {
            throw new OrderNotFoundException(orderId);
        } catch (FeignException ex) {
            throw new OrderServiceUnavailableException(ex);
        }
    }

    private List<DeliveryDto> fetchDeliveries(Long orderId) {
        try {
            return deliveryClient.findByOrderId(orderId);
        } catch (FeignException ex) {
            throw new RemoteServiceUnavailableException("delivery", ex);
        }
    }

    private PaymentDto fetchPayment(Long orderId) {
        try {
            return paymentClient.findPaymentByOrderId(orderId);
        } catch (FeignException.NotFound ex) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Remboursement impossible : aucun paiement pour la commande " + orderId);
        } catch (FeignException ex) {
            throw new RemoteServiceUnavailableException("payment", ex);
        }
    }

    private List<RefundDto> fetchRefunds(Long disputeId) {
        try {
            return paymentClient.findRefundsByDispute(disputeId);
        } catch (FeignException ex) {
            throw new RemoteServiceUnavailableException("payment", ex);
        }
    }

    private RefundDto createRefund(RefundRequest request) {
        try {
            return paymentClient.createRefund(request);
        } catch (FeignException ex) {
            throw new RemoteServiceUnavailableException("payment", ex);
        }
    }
}
