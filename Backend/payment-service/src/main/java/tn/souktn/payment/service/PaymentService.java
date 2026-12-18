package tn.souktn.payment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.souktn.payment.entity.InvoiceStatus;
import tn.souktn.payment.entity.Payment;
import tn.souktn.payment.entity.PaymentStatus;
import tn.souktn.payment.exception.ConflictException;
import tn.souktn.payment.exception.NotFoundException;
import tn.souktn.payment.messaging.PaymentStatusEvent;
import tn.souktn.payment.repository.PaymentHoldRepository;
import tn.souktn.payment.repository.PaymentRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class PaymentService {

    private final PaymentRepository repository;
    private final PaymentHoldRepository holds;
    private final ApplicationEventPublisher events;

    public Payment create(Payment payment) {
        if (repository.existsByOrderId(payment.getOrderId())) {
            throw new ConflictException("Un paiement existe déjà pour la commande " + payment.getOrderId());
        }
        payment.setId(null);
        if (payment.getInvoice() != null && payment.getInvoice().getInvoiceNumber() == null) {
            payment.getInvoice().setInvoiceNumber("INV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        }
        return repository.save(payment);
    }

    @Transactional(readOnly = true)
    public List<Payment> findAll(String userId) {
        return userId == null ? repository.findAll() : repository.findByUserId(userId);
    }

    @Transactional(readOnly = true)
    public Payment findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Paiement " + id + " introuvable"));
    }

    @Transactional(readOnly = true)
    public Payment findByOrderId(Long orderId) {
        return repository.findByOrderId(orderId)
                .orElseThrow(() -> new NotFoundException("Aucun paiement pour la commande " + orderId));
    }

    public Payment update(Long id, Payment data) {
        Payment payment = findById(id);
        ensureNotFrozen(payment, false);
        payment.setAmount(data.getAmount());
        payment.setCurrency(data.getCurrency());
        payment.setMethod(data.getMethod());
        return payment;   // modifié dans une transaction : Hibernate enregistre tout seul
    }

    public Payment updateStatus(Long id, PaymentStatus status) {
        Payment payment = findById(id);
        // Un paiement gelé par un litige accepte seulement les statuts de remboursement
        boolean refundStatus = status == PaymentStatus.REFUNDED || status == PaymentStatus.PARTIALLY_REFUNDED;
        ensureNotFrozen(payment, refundStatus);
        PaymentStatus previous = payment.getStatus();
        payment.setStatus(status);

        // Message RabbitMQ envoyé après le commit, une seule fois par transition
        if (previous != status) {
            if (status == PaymentStatus.COMPLETED) {
                if (payment.getInvoice() != null && payment.getInvoice().getStatus() == InvoiceStatus.DRAFT) {
                    payment.getInvoice().setStatus(InvoiceStatus.ISSUED);   // la facture est émise à l'encaissement
                    payment.getInvoice().setIssuedAt(LocalDateTime.now());
                }
                events.publishEvent(PaymentStatusEvent.completed(payment));
            } else if (status == PaymentStatus.FAILED) {
                events.publishEvent(PaymentStatusEvent.failed(payment));
            }
        }
        return payment;
    }

    public void delete(Long id) {
        Payment payment = findById(id);
        ensureNotFrozen(payment, false);
        repository.delete(payment);
    }

    private void ensureNotFrozen(Payment payment, boolean refundOperation) {
        if (!refundOperation && holds.existsByOrderIdAndActiveTrue(payment.getOrderId())) {
            throw new ConflictException("Paiement gelé : un litige est en cours sur la commande " + payment.getOrderId());
        }
    }
}
