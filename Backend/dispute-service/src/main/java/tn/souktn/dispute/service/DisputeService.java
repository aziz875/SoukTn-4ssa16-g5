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
import tn.souktn.dispute.client.OrderItemDto;
import tn.souktn.dispute.client.PaymentClient;
import tn.souktn.dispute.client.PaymentDto;
import tn.souktn.dispute.client.RefundDto;
import tn.souktn.dispute.client.TrackingEventDto;
import tn.souktn.dispute.dto.DisputeStats;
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
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
@Transactional
public class DisputeService {

    /** Statuts d'un litige encore en cours de traitement. */
    private static final Set<DisputeStatus> ACTIVE =
            EnumSet.of(DisputeStatus.OPEN, DisputeStatus.UNDER_REVIEW, DisputeStatus.ESCALATED,
                    DisputeStatus.RESOLVING);

    private final DisputeRepository repository;
    private final DisputeNotificationRepository notifications;
    private final OrderClient orderClient;
    private final DeliveryClient deliveryClient;
    private final PaymentClient paymentClient;
    private final ApplicationEventPublisher events;
    private final long maxDaysAfterOrder;
    private final Duration escalationThreshold;
    private final Duration reminderLeadTime;

    public DisputeService(DisputeRepository repository,
                          DisputeNotificationRepository notifications,
                          OrderClient orderClient,
                          DeliveryClient deliveryClient,
                          PaymentClient paymentClient,
                          ApplicationEventPublisher events,
                          @Value("${dispute.eligibility.max-days-after-order:14}") long maxDaysAfterOrder,
                          @Value("${dispute.escalation.threshold:P3D}") Duration escalationThreshold,
                          @Value("${dispute.reminder.lead-time:P1D}") Duration reminderLeadTime) {
        this.repository = repository;
        this.notifications = notifications;
        this.orderClient = orderClient;
        this.deliveryClient = deliveryClient;
        this.paymentClient = paymentClient;
        this.events = events;
        this.maxDaysAfterOrder = maxDaysAfterOrder;
        this.escalationThreshold = escalationThreshold;
        this.reminderLeadTime = reminderLeadTime;
    }

    // ------------------------------------------------------------------
    // Création : S1 + S2 + S5 (service order) et S3 (service delivery)
    // ------------------------------------------------------------------
    public Dispute create(Dispute dispute) {
        requireReasonType(dispute.getReasonType());

        OrderDto order = fetchOrder(dispute.getOrderId());                         // appel Order
        checkOrderEligible(order);                                                 // S1
        checkOwnership(order, dispute);                                            // S5 : acheteur et vendeur réels
        applyClaim(dispute, dispute.getClaimedAmount(), order);                    // S2 (+ litige par article)
        checkReasonMatchesDelivery(dispute.getOrderId(), dispute.getReasonType()); // S3 : appel Delivery
        checkNoActiveDuplicate(dispute);

        dispute.setId(null); // l'id est toujours généré par la base
        dispute.setStatus(DisputeStatus.OPEN);
        dispute.setPriority(DisputePriority.NORMAL);
        dispute.setRefundId(null);
        dispute.setVendorResponse(null);
        dispute.setVendorRespondedAt(null);
        dispute.setReminderSentAt(null);
        dispute.setResolutionNote(null);
        dispute.setStatusBeforeRefund(null);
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
    public DisputeStats vendorStats(Long vendorId) {
        return DisputeStats.of(vendorId, repository.findByVendorId(vendorId));
    }

    @Transactional(readOnly = true)
    public DisputeStats customerStats(Long customerId) {
        return DisputeStats.of(customerId, repository.findByCustomerId(customerId));
    }

    @Transactional(readOnly = true)
    public List<Dispute> customerHistory(Long customerId) {
        return repository.findByCustomerId(customerId);
    }

    @Transactional(readOnly = true)
    public List<DisputeNotification> findNotifications(Long id) {
        findById(id);
        return notifications.findByDisputeIdOrderByIdAsc(id);
    }

    public Dispute update(Long id, Dispute data) {
        Dispute existing = findById(id);
        DisputeStatus oldStatus = existing.getStatus();

        if (oldStatus == DisputeStatus.RESOLVING) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Remboursement en cours : litige non modifiable");
        }
        if ((data.getStatus() == DisputeStatus.RESOLVED || data.getStatus() == DisputeStatus.RESOLVING)
                && data.getStatus() != oldStatus) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Pour résoudre un litige, utilisez POST /api/disputes/" + id + "/resolve?accepted=true");
        }
        if (data.getStatus() != null && data.getStatus() != oldStatus) {
            requireTransition(oldStatus, data.getStatus());
        }

        boolean orderChanged = !existing.getOrderId().equals(data.getOrderId());
        boolean partiesChanged = !existing.getCustomerId().equals(data.getCustomerId())
                || !existing.getVendorId().equals(data.getVendorId());
        boolean itemChanged = !java.util.Objects.equals(existing.getOrderItemId(), data.getOrderItemId())
                || !java.util.Objects.equals(existing.getItemQuantity(), data.getItemQuantity());
        DisputeReasonType newType = data.getReasonType() != null ? data.getReasonType() : existing.getReasonType();
        boolean typeChanged = newType != null && newType != existing.getReasonType();

        // On ne rappelle les autres services que si la commande, les parties, l'article, le montant ou le motif change
        if (orderChanged || partiesChanged || itemChanged || data.getClaimedAmount() != null) {
            OrderDto order = fetchOrder(data.getOrderId());
            if (orderChanged) {
                checkOrderEligible(order);
            }
            existing.setCustomerId(data.getCustomerId());
            existing.setVendorId(data.getVendorId());
            existing.setOrderItemId(data.getOrderItemId());
            existing.setItemQuantity(data.getItemQuantity());
            checkOwnership(order, existing);
            // montant demandé : celui du corps ; sinon on le recalcule seulement si la commande ou l'article change
            BigDecimal requested = data.getClaimedAmount() != null ? data.getClaimedAmount()
                    : (orderChanged || itemChanged ? null : existing.getClaimedAmount());
            applyClaim(existing, requested, order);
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
            saveAndPublish(saved, oldStatus);
        }
        return saved;
    }

    public void delete(Long id) {
        Dispute existing = findById(id);
        if (existing.getStatus() == DisputeStatus.RESOLVING) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Remboursement en cours : litige non supprimable");
        }
        repository.delete(existing);
    }

    // ------------------------------------------------------------------
    // S6 : réponse du vendeur (le litige passe en UNDER_REVIEW)
    // ------------------------------------------------------------------
    public Dispute vendorRespond(Long id, Long vendorId, String message) {
        Dispute dispute = findById(id);
        if (!dispute.getVendorId().equals(vendorId)) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN,
                    "Seul le vendeur concerné par ce litige peut y répondre");
        }
        if (dispute.getVendorResponse() != null) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Le vendeur a déjà répondu à ce litige");
        }
        DisputeStatus oldStatus = dispute.getStatus();
        requireTransition(oldStatus, DisputeStatus.UNDER_REVIEW);

        dispute.setVendorResponse(message);
        dispute.setVendorRespondedAt(LocalDateTime.now());
        dispute.setStatus(DisputeStatus.UNDER_REVIEW);
        return saveAndPublish(dispute, oldStatus);
    }

    // ------------------------------------------------------------------
    // S4 : résolution. Le remboursement est une saga asynchrone avec payment :
    // RESOLVING + refund.requested -> refund.completed (RESOLVED) ou refund.failed (compensation)
    // ------------------------------------------------------------------
    public Dispute resolve(Long id, boolean accepted) {
        return resolve(id, accepted, null);
    }

    public Dispute resolve(Long id, boolean accepted, String note) {
        Dispute dispute = findById(id);
        DisputeStatus oldStatus = dispute.getStatus();
        if (oldStatus.isClosed()) {
            throw new BusinessRuleException(HttpStatus.CONFLICT, "Le litige est déjà clôturé (" + oldStatus + ")");
        }
        if (note != null) {
            dispute.setResolutionNote(truncate(note));
        }

        if (oldStatus == DisputeStatus.RESOLVING) {
            if (!accepted) {
                throw new BusinessRuleException(HttpStatus.CONFLICT, "Remboursement en cours : rejet impossible");
            }
            events.publishEvent(DisputeEvent.refundRequested(dispute)); // renvoi si le message s'est perdu
            return dispute;
        }

        if (!accepted) {
            requireTransition(oldStatus, DisputeStatus.REJECTED);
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

        requireTransition(oldStatus, DisputeStatus.RESOLVING);
        dispute.setClaimedAmount(amount);
        dispute.setStatusBeforeRefund(oldStatus);
        dispute.setStatus(DisputeStatus.RESOLVING);
        Dispute saved = saveAndPublish(dispute, oldStatus);
        events.publishEvent(DisputeEvent.refundRequested(saved));
        return saved;
    }

    /** Saga : payment a remboursé. Ignoré si le litige n'attend plus de réponse (message reçu deux fois). */
    public void completeRefund(Long id, Long refundId) {
        Dispute dispute = repository.findById(id).orElse(null);
        if (dispute == null || dispute.getStatus() != DisputeStatus.RESOLVING) {
            return;
        }
        dispute.setRefundId(refundId);
        dispute.setStatus(DisputeStatus.RESOLVED);
        saveAndPublish(dispute, DisputeStatus.RESOLVING);
    }

    /** Saga : payment a refusé. Compensation : le litige reprend son statut précédent. */
    public void failRefund(Long id, String cause) {
        Dispute dispute = repository.findById(id).orElse(null);
        if (dispute == null || dispute.getStatus() != DisputeStatus.RESOLVING) {
            return;
        }
        DisputeStatus previous = dispute.getStatusBeforeRefund() != null
                ? dispute.getStatusBeforeRefund() : DisputeStatus.UNDER_REVIEW;
        dispute.setStatus(previous);
        dispute.setPriority(DisputePriority.HIGH);
        dispute.setResolutionNote(truncate("Remboursement échoué : " + cause));
        saveAndPublish(dispute, DisputeStatus.RESOLVING);
    }

    /** Le service user a bloqué un vendeur : ses litiges en attente sont escaladés. */
    public int escalateVendor(Long vendorId) {
        List<Dispute> open = repository.findByVendorIdAndStatusIn(vendorId,
                EnumSet.of(DisputeStatus.OPEN, DisputeStatus.UNDER_REVIEW));
        for (Dispute dispute : open) {
            DisputeStatus oldStatus = dispute.getStatus();
            dispute.setStatus(DisputeStatus.ESCALATED);
            dispute.setPriority(DisputePriority.HIGH);
            dispute.setResolutionNote("Vendeur bloqué : litige escaladé");
            saveAndPublish(dispute, oldStatus);
        }
        return open.size();
    }

    /** Passe un litige OPEN en UNDER_REVIEW et mémorise pourquoi (utilisé par l'évaluation automatique). */
    public Dispute markUnderReview(Long id, String note) {
        Dispute dispute = findById(id);
        DisputeStatus oldStatus = dispute.getStatus();
        dispute.setResolutionNote(truncate(note));
        if (oldStatus == DisputeStatus.OPEN) {
            dispute.setStatus(DisputeStatus.UNDER_REVIEW);
            return saveAndPublish(dispute, oldStatus);
        }
        return repository.save(dispute);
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
            saveAndPublish(dispute, oldStatus);
        }
        return overdue.size();
    }

    // ------------------------------------------------------------------
    // A5 : rappel au vendeur avant l'escalade (une seule fois par litige)
    // ------------------------------------------------------------------
    public int remindVendors() {
        Duration lead = escalationThreshold.minus(reminderLeadTime);
        if (lead.isNegative()) {
            lead = Duration.ZERO; // seuil d'escalade plus court que le délai de rappel (mode test) : rappel immédiat
        }
        LocalDateTime limit = LocalDateTime.now().minus(lead);
        List<Dispute> due = repository.findByStatusAndReminderSentAtIsNullAndCreatedAtBefore(DisputeStatus.OPEN, limit);
        for (Dispute dispute : due) {
            dispute.setReminderSentAt(LocalDateTime.now());
            repository.save(dispute);
            events.publishEvent(DisputeEvent.reminder(dispute));
        }
        return due.size();
    }

    // ------------------------------------------------------------------
    // A4 : réaction aux événements de livraison (consommés depuis RabbitMQ)
    // ------------------------------------------------------------------
    public int onDeliveryStatusChanged(Long orderId, String newStatus, String deliveredAt) {
        if ("DELIVERED".equals(newStatus)) {
            // Le colis est livré : un litige "non reçu" encore ouvert doit être vérifié par un humain
            List<Dispute> affected = repository.findByOrderIdAndReasonTypeAndStatusIn(orderId,
                    DisputeReasonType.NOT_RECEIVED, EnumSet.of(DisputeStatus.OPEN, DisputeStatus.ESCALATED));
            for (Dispute dispute : affected) {
                DisputeStatus oldStatus = dispute.getStatus();
                dispute.setStatus(DisputeStatus.UNDER_REVIEW);
                dispute.setResolutionNote(truncate("Livraison confirmée"
                        + (deliveredAt == null || deliveredAt.isBlank() ? "" : " le " + deliveredAt)
                        + " : le litige NOT_RECEIVED est à vérifier"));
                saveAndPublish(dispute, oldStatus);
            }
            return affected.size();
        }
        if ("CANCELLED".equals(newStatus)) {
            // Livraison annulée : le colis n'a jamais été expédié, les litiges "non reçu" deviennent prioritaires
            List<Dispute> affected = repository.findByOrderIdAndReasonTypeAndStatusIn(orderId,
                    DisputeReasonType.NOT_RECEIVED, ACTIVE);
            int updated = 0;
            for (Dispute dispute : affected) {
                if (dispute.getPriority() != DisputePriority.HIGH) {
                    dispute.setPriority(DisputePriority.HIGH);
                    dispute.setResolutionNote("Livraison annulée : litige prioritaire");
                    repository.save(dispute);
                    updated++;
                }
            }
            return updated;
        }
        if ("FAILED".equals(newStatus) || "RETURNED".equals(newStatus)) {
            return openForFailedDelivery(orderId, newStatus);
        }
        return 0;
    }

    /** Livraison échouée ou retournée : un litige NOT_RECEIVED est ouvert pour chaque article de la commande. */
    private int openForFailedDelivery(Long orderId, String deliveryStatus) {
        if (!repository.findByOrderIdAndStatusIn(orderId, EnumSet.allOf(DisputeStatus.class)).isEmpty()) {
            return 0; // la commande a déjà un litige
        }
        OrderDto order;
        try {
            order = fetchOrder(orderId);
        } catch (OrderNotFoundException ex) {
            return 0;
        }
        if ("PENDING".equals(order.status()) || "CANCELLED".equals(order.status())
                || order.userId() == null || !order.userId().matches("\\d{1,18}")) {
            return 0;
        }
        int opened = 0;
        for (OrderItemDto item : order.safeItems()) {
            if (item.shopId() == null || item.lineTotal() == null || item.lineTotal().signum() <= 0) {
                continue;
            }
            Dispute dispute = new Dispute();
            dispute.setOrderId(orderId);
            dispute.setCustomerId(Long.valueOf(order.userId()));
            dispute.setVendorId(item.shopId());
            dispute.setOrderItemId(item.id());
            dispute.setItemQuantity(item.quantity());
            dispute.setClaimedAmount(item.lineTotal());
            dispute.setReasonType(DisputeReasonType.NOT_RECEIVED);
            dispute.setReason("Livraison " + deliveryStatus);
            dispute.setDescription("Litige ouvert automatiquement : la livraison est " + deliveryStatus);
            dispute.setStatus(DisputeStatus.OPEN);
            dispute.setPriority(DisputePriority.HIGH);
            events.publishEvent(DisputeEvent.opened(repository.save(dispute)));
            opened++;
        }
        return opened;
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

    private void requireTransition(DisputeStatus from, DisputeStatus to) {
        if (!from.canTransitionTo(to)) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Transition de statut interdite : " + from + " -> " + to);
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

    /**
     * S5 : le client doit être l'acheteur de la commande, et le vendeur doit vendre l'article contesté
     * (ou au moins un article de la commande si le litige porte sur toute la commande).
     * Convention du projet : vendorId d'un litige = shopId des articles de la commande.
     */
    private void checkOwnership(OrderDto order, Dispute dispute) {
        if (order.userId() != null && !order.userId().equals(String.valueOf(dispute.getCustomerId()))) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN,
                    "Ce client n'est pas l'acheteur de la commande " + order.id());
        }
        List<OrderItemDto> items = order.safeItems();
        if (items.isEmpty()) {
            return; // le service order n'a pas renvoyé les articles : on ne peut pas vérifier le vendeur
        }
        Long itemId = dispute.getOrderItemId();
        if (itemId != null) {
            OrderItemDto item = findItem(order, itemId);
            if (item.shopId() != null && !item.shopId().equals(dispute.getVendorId())) {
                throw new BusinessRuleException(HttpStatus.FORBIDDEN,
                        "Ce vendeur ne vend pas l'article " + itemId + " de la commande " + order.id());
            }
        } else if (items.stream().noneMatch(i -> dispute.getVendorId().equals(i.shopId()))) {
            throw new BusinessRuleException(HttpStatus.FORBIDDEN,
                    "Ce vendeur n'a aucun article dans la commande " + order.id());
        }
    }

    private OrderItemDto findItem(OrderDto order, Long itemId) {
        return order.safeItems().stream()
                .filter(i -> itemId.equals(i.id()))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException(HttpStatus.NOT_FOUND,
                        "Article " + itemId + " introuvable dans la commande " + order.id()));
    }

    /**
     * S2 : fixe le montant réclamé.
     *  - litige sur toute la commande : absent = total de la commande, présent = au plus le total ;
     *  - litige sur un article : absent = prix unitaire x quantité contestée, présent = au plus ce montant.
     */
    private void applyClaim(Dispute dispute, BigDecimal requested, OrderDto order) {
        Long itemId = dispute.getOrderItemId();
        if (itemId == null) {
            dispute.setItemQuantity(null);
            dispute.setClaimedAmount(resolveClaimedAmount(requested, order));
            return;
        }
        OrderItemDto item = findItem(order, itemId);
        int quantity = dispute.getItemQuantity() != null ? dispute.getItemQuantity() : item.quantity();
        if (quantity < 1 || quantity > item.quantity()) {
            throw new BusinessRuleException(HttpStatus.BAD_REQUEST,
                    "itemQuantity doit être compris entre 1 et " + item.quantity());
        }
        if (item.unitPrice() == null) {
            throw new OrderServiceUnavailableException(
                    new IllegalStateException("Le service order n'a pas renvoyé le prix de l'article " + itemId));
        }
        BigDecimal max = item.unitPrice().multiply(BigDecimal.valueOf(quantity));
        if (requested != null && requested.compareTo(max) > 0) {
            throw new InvalidClaimedAmountException(requested, max);
        }
        dispute.setItemQuantity(quantity);
        dispute.setClaimedAmount(requested != null ? requested : max);
    }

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

    /** Un seul litige actif à la fois par commande (ou par article de la commande). */
    private void checkNoActiveDuplicate(Dispute dispute) {
        boolean conflict = repository.findByOrderIdAndStatusIn(dispute.getOrderId(), ACTIVE).stream()
                .anyMatch(other -> other.getOrderItemId() == null
                        || dispute.getOrderItemId() == null
                        || other.getOrderItemId().equals(dispute.getOrderItemId()));
        if (conflict) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Un litige est déjà en cours sur cette commande (ou sur cet article)");
        }
    }

    private Dispute saveAndPublish(Dispute dispute, DisputeStatus oldStatus) {
        Dispute saved = repository.save(dispute);
        events.publishEvent(DisputeEvent.statusChanged(saved, oldStatus));
        if (saved.getStatus() == DisputeStatus.ESCALATED && oldStatus != DisputeStatus.ESCALATED) {
            events.publishEvent(DisputeEvent.escalated(saved));
        }
        if (saved.getStatus().isClosed() && !oldStatus.isClosed()) {
            events.publishEvent(DisputeEvent.closed(saved));
        }
        return saved;
    }

    private String truncate(String text) {
        if (text == null) {
            return null;
        }
        return text.length() <= 500 ? text : text.substring(0, 497) + "...";
    }

    // ------------------------------------------------------------------
    // Appels synchrones vers les autres microservices (OpenFeign + Eureka)
    // Publics : réutilisés par DisputeAssessmentService (ne pas les rendre privés, le proxy transactionnel
    // de Spring n'intercepte pas correctement les méthodes non publiques).
    // ------------------------------------------------------------------

    public OrderDto fetchOrder(Long orderId) {
        try {
            return orderClient.findById(orderId);
        } catch (FeignException.NotFound ex) {
            throw new OrderNotFoundException(orderId);
        } catch (FeignException ex) {
            throw new OrderServiceUnavailableException(ex);
        }
    }

    public List<DeliveryDto> fetchDeliveries(Long orderId) {
        try {
            // les enlèvements de retour ne comptent pas comme livraison de la commande
            return deliveryClient.findByOrderId(orderId).stream()
                    .filter(d -> d.returnForDisputeId() == null)
                    .toList();
        } catch (FeignException ex) {
            throw new RemoteServiceUnavailableException("delivery", ex);
        }
    }

    public List<TrackingEventDto> fetchTrackingEvents(Long deliveryId) {
        try {
            return deliveryClient.findTrackingEvents(deliveryId);
        } catch (FeignException ex) {
            throw new RemoteServiceUnavailableException("delivery", ex);
        }
    }

    public PaymentDto fetchPayment(Long orderId) {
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

}
