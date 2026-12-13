package tn.souktn.dispute.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tn.souktn.dispute.client.DeliveryDto;
import tn.souktn.dispute.client.OrderDto;
import tn.souktn.dispute.client.PaymentDto;
import tn.souktn.dispute.client.TrackingEventDto;
import tn.souktn.dispute.dto.AssessmentDecision;
import tn.souktn.dispute.dto.AssessmentResult;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeReasonType;
import tn.souktn.dispute.entity.DisputeStatus;
import tn.souktn.dispute.exception.BusinessRuleException;
import tn.souktn.dispute.exception.RemoteServiceUnavailableException;
import tn.souktn.dispute.repository.DisputeRepository;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * S8 : évaluation automatique d'un litige à partir de données de trois services (delivery, payment, order)
 * et de l'historique local du client. Renvoie une décision AUTO_ACCEPT, AUTO_REJECT ou MANUAL_REVIEW avec
 * les raisons. Avec apply=true la décision est appliquée (remboursement, rejet ou passage en UNDER_REVIEW).
 *
 * Règles (seuils configurables dans application.yml, section dispute.auto) :
 *  NOT_RECEIVED
 *    - livraison DELIVERED                       -> AUTO_REJECT (la livraison est confirmée)
 *    - livraison annulée ou sans mouvement depuis stuck-days jours, paiement encaissé, montant <= plafond,
 *      client sans abus                          -> AUTO_ACCEPT
 *    - sinon                                     -> MANUAL_REVIEW
 *  DEFECTIVE
 *    - livré depuis moins de defective-window-days jours, vendeur sans réponse, paiement encaissé,
 *      montant <= plafond, client sans abus      -> AUTO_ACCEPT
 *    - sinon                                     -> MANUAL_REVIEW
 *  "Client sans abus" : moins de abuse-threshold litiges déjà rejetés pour ce client.
 */
@Service
public class DisputeAssessmentService {

    private final DisputeService disputes;
    private final DisputeRepository repository;
    private final long stuckDays;
    private final BigDecimal maxAutoRefund;
    private final long defectiveWindowDays;
    private final long abuseThreshold;

    public DisputeAssessmentService(DisputeService disputes,
                                    DisputeRepository repository,
                                    @Value("${dispute.auto.stuck-days:5}") long stuckDays,
                                    @Value("${dispute.auto.max-auto-refund:100}") BigDecimal maxAutoRefund,
                                    @Value("${dispute.auto.defective-window-days:7}") long defectiveWindowDays,
                                    @Value("${dispute.auto.abuse-threshold:3}") long abuseThreshold) {
        this.disputes = disputes;
        this.repository = repository;
        this.stuckDays = stuckDays;
        this.maxAutoRefund = maxAutoRefund;
        this.defectiveWindowDays = defectiveWindowDays;
        this.abuseThreshold = abuseThreshold;
    }

    public AssessmentResult assess(Long disputeId, boolean apply) {
        Dispute dispute = disputes.findById(disputeId);
        if (dispute.getStatus().isClosed() || dispute.getStatus() == DisputeStatus.RESOLVING) {
            throw new BusinessRuleException(HttpStatus.CONFLICT,
                    "Le litige est clôturé ou en cours de remboursement (" + dispute.getStatus() + ")");
        }

        OrderDto order = disputes.fetchOrder(dispute.getOrderId());                       // appel Order
        List<DeliveryDto> deliveries = disputes.fetchDeliveries(dispute.getOrderId());    // appel Delivery
        DeliveryDto latest = deliveries.stream().max(Comparator.comparing(DeliveryDto::id)).orElse(null);

        PaymentDto payment = null;                                                        // appel Payment
        boolean paymentFound = true;
        try {
            payment = disputes.fetchPayment(dispute.getOrderId());
        } catch (BusinessRuleException ex) {
            paymentFound = false;
        }

        List<String> evidence = new ArrayList<>();
        List<String> blockers = new ArrayList<>();

        // --- blocages communs à toute acceptation automatique ---
        boolean paymentCaptured = payment != null
                && Set.of("COMPLETED", "PARTIALLY_REFUNDED").contains(payment.status());
        if (!paymentFound) {
            blockers.add("aucun paiement trouvé pour la commande");
        } else if (!paymentCaptured) {
            blockers.add("paiement non encaissé (statut " + payment.status() + ")");
        }

        BigDecimal amount = dispute.getClaimedAmount() != null ? dispute.getClaimedAmount() : order.totalAmount();
        if (amount == null || amount.compareTo(maxAutoRefund) > 0) {
            blockers.add("montant supérieur au plafond de remboursement automatique ("
                    + maxAutoRefund.stripTrailingZeros().toPlainString() + ")");
        }

        long rejectedBefore = repository.countByCustomerIdAndStatus(dispute.getCustomerId(), DisputeStatus.REJECTED);
        if (rejectedBefore >= abuseThreshold) {
            blockers.add("client à risque : " + rejectedBefore + " litiges déjà rejetés");
        }

        // --- règles selon le motif ---
        AssessmentDecision decision = AssessmentDecision.MANUAL_REVIEW;
        if (latest == null) {
            blockers.add("aucune livraison enregistrée");
        } else if (dispute.getReasonType() == DisputeReasonType.NOT_RECEIVED) {
            decision = assessNotReceived(latest, evidence, blockers);
        } else {
            decision = assessDefective(dispute, latest, evidence, blockers);
        }

        List<String> reasons = new ArrayList<>(evidence);
        if (decision == AssessmentDecision.MANUAL_REVIEW) {
            reasons.addAll(blockers);
        }

        // --- application de la décision ---
        boolean applied = false;
        if (apply) {
            String note = "Évaluation automatique : " + decision + " (" + String.join("; ", reasons) + ")";
            switch (decision) {
                case AUTO_ACCEPT -> disputes.resolve(disputeId, true, note);
                case AUTO_REJECT -> disputes.resolve(disputeId, false, note);
                case MANUAL_REVIEW -> disputes.markUnderReview(disputeId, note);
            }
            applied = true;
        }
        return new AssessmentResult(disputeId, decision, reasons, applied, disputes.findById(disputeId).getStatus());
    }

    private AssessmentDecision assessNotReceived(DeliveryDto latest, List<String> evidence, List<String> blockers) {
        if ("DELIVERED".equals(latest.status())) {
            evidence.add("la livraison est confirmée" + (latest.deliveredAt() != null
                    ? " le " + latest.deliveredAt() : ""));
            return AssessmentDecision.AUTO_REJECT;
        }

        boolean cancelled = "CANCELLED".equals(latest.status());
        boolean stuck = cancelled;
        if (cancelled) {
            evidence.add("la livraison a été annulée : le colis n'a pas été expédié");
        } else {
            LocalDateTime lastMove = lastMovement(latest, blockers);
            long idleDays = lastMove == null ? 0 : Duration.between(lastMove, LocalDateTime.now()).toDays();
            evidence.add("dernier mouvement du colis il y a " + idleDays + " jour(s) (statut " + latest.status() + ")");
            stuck = lastMove != null && idleDays >= stuckDays;
            if (!stuck) {
                blockers.add("la livraison est encore dans les délais normaux (seuil " + stuckDays + " jours)");
            }
        }
        return blockers.isEmpty() && stuck ? AssessmentDecision.AUTO_ACCEPT : AssessmentDecision.MANUAL_REVIEW;
    }

    private AssessmentDecision assessDefective(Dispute dispute, DeliveryDto latest,
                                               List<String> evidence, List<String> blockers) {
        if (!"DELIVERED".equals(latest.status())) {
            blockers.add("colis non livré (" + latest.status() + ") : le motif DEFECTIVE est incohérent");
        } else {
            LocalDateTime base = latest.deliveredAt() != null ? latest.deliveredAt() : latest.createdAt();
            long days = base == null ? Long.MAX_VALUE : Duration.between(base, LocalDateTime.now()).toDays();
            evidence.add("colis livré" + (base != null ? " il y a " + days + " jour(s)" : ""));
            if (days > defectiveWindowDays) {
                blockers.add("réclamation hors de la fenêtre de " + defectiveWindowDays + " jours après la livraison");
            }
        }
        if (dispute.getVendorResponse() != null) {
            blockers.add("le vendeur a répondu au litige : examen humain nécessaire");
        }
        return blockers.isEmpty() ? AssessmentDecision.AUTO_ACCEPT : AssessmentDecision.MANUAL_REVIEW;
    }

    /** Date du dernier événement de suivi (ou de création de la livraison si le suivi est indisponible). */
    private LocalDateTime lastMovement(DeliveryDto delivery, List<String> blockers) {
        try {
            return disputes.fetchTrackingEvents(delivery.id()).stream()
                    .map(TrackingEventDto::eventTime)
                    .filter(Objects::nonNull)
                    .max(Comparator.naturalOrder())
                    .orElse(delivery.createdAt());
        } catch (RemoteServiceUnavailableException ex) {
            blockers.add("historique de suivi indisponible");
            return delivery.createdAt();
        }
    }
}
