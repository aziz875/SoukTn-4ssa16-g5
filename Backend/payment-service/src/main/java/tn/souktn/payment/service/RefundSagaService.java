package tn.souktn.payment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.payment.entity.Payment;
import tn.souktn.payment.entity.PaymentStatus;
import tn.souktn.payment.entity.Refund;
import tn.souktn.payment.entity.RefundStatus;
import tn.souktn.payment.repository.PaymentRepository;
import tn.souktn.payment.repository.RefundRepository;

import java.math.BigDecimal;

/** Exécute le remboursement demandé par dispute (saga). Idempotent : un litige n'est remboursé qu'une fois. */
@Service
@RequiredArgsConstructor
@Transactional
public class RefundSagaService {

    private final PaymentRepository payments;
    private final RefundRepository refunds;

    /** refundId renseigné = succès ; sinon cause explique le refus. */
    public record Outcome(Long refundId, String cause) {
    }

    public Outcome refund(Long disputeId, Long orderId, BigDecimal amount, String reason) {
        Refund done = refunds.findByDisputeId(disputeId).stream()
                .filter(r -> r.getStatus() != RefundStatus.FAILED)
                .findFirst()
                .orElse(null);
        if (done != null) {
            return new Outcome(done.getId(), null);
        }
        Payment payment = payments.findByOrderId(orderId).orElse(null);
        if (payment == null) {
            return new Outcome(null, "aucun paiement pour la commande " + orderId);
        }
        if (payment.getStatus() != PaymentStatus.COMPLETED
                && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            return new Outcome(null, "paiement non encaissé (" + payment.getStatus() + ")");
        }
        BigDecimal refunded = payment.getRefunds().stream()
                .filter(r -> r.getStatus() != RefundStatus.FAILED)
                .map(Refund::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = refunded.add(amount);
        if (total.compareTo(payment.getAmount()) > 0) {
            return new Outcome(null, "le total remboursé dépasserait le montant payé");
        }
        Refund refund = new Refund();
        refund.setDisputeId(disputeId);
        refund.setAmount(amount);
        refund.setReason(reason);
        refund.setStatus(RefundStatus.COMPLETED);
        refund = refunds.save(refund);
        payment.getRefunds().add(refund);
        payment.setStatus(total.compareTo(payment.getAmount()) == 0
                ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
        return new Outcome(refund.getId(), null);
    }
}
