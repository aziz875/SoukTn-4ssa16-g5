package tn.souktn.payment.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.payment.entity.Payment;
import tn.souktn.payment.entity.PaymentHold;
import tn.souktn.payment.repository.PaymentHoldRepository;
import tn.souktn.payment.repository.PaymentRepository;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class PaymentHoldService {

    private static final Logger log = LoggerFactory.getLogger(PaymentHoldService.class);

    private final PaymentHoldRepository holds;
    private final PaymentRepository payments;

    public PaymentHoldService(PaymentHoldRepository holds, PaymentRepository payments) {
        this.holds = holds;
        this.payments = payments;
    }

    /** Un litige est ouvert : on gèle le paiement de la commande (s'il existe). */
    public void freeze(Long disputeId, Long orderId) {
        if (holds.existsByDisputeIdAndActiveTrue(disputeId)) {
            return; // message reçu deux fois : déjà gelé
        }
        Optional<Payment> payment = payments.findByOrderId(orderId);
        if (payment.isEmpty()) {
            log.info("Litige {} : aucun paiement à geler pour la commande {}", disputeId, orderId);
            return;
        }
        holds.save(new PaymentHold(payment.get().getId(), orderId, disputeId,
                "Litige #" + disputeId + " en cours"));
        log.info("Paiement {} gelé (litige {}, commande {})", payment.get().getId(), disputeId, orderId);
    }

    /** Le litige est clôturé (RESOLVED ou REJECTED) : on dégèle le paiement. */
    public void release(Long disputeId) {
        List<PaymentHold> active = holds.findByDisputeIdAndActiveTrue(disputeId);
        active.forEach(PaymentHold::release);
        if (!active.isEmpty()) {
            log.info("Paiement dégelé (litige {} clôturé)", disputeId);
        }
    }

    @Transactional(readOnly = true)
    public List<PaymentHold> findAll() {
        return holds.findAll();
    }

    @Transactional(readOnly = true)
    public List<PaymentHold> findByOrderId(Long orderId) {
        return holds.findByOrderId(orderId);
    }
}
