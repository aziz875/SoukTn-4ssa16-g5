package tn.souktn.payment.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Gel d'un paiement pendant un litige (créé par le consommateur RabbitMQ).
 * Tant qu'un gel est actif, le paiement ne peut ni être annulé, ni supprimé, ni modifié :
 * seuls les statuts de remboursement sont acceptés.
 */
@Entity
@Table(name = "payment_holds")
public class PaymentHold {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long paymentId;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private Long disputeId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(length = 200)
    private String reason;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private LocalDateTime releasedAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public PaymentHold() {
    }

    public PaymentHold(Long paymentId, Long orderId, Long disputeId, String reason) {
        this.paymentId = paymentId;
        this.orderId = orderId;
        this.disputeId = disputeId;
        this.reason = reason;
    }

    public Long getId() { return id; }
    public Long getPaymentId() { return paymentId; }
    public Long getOrderId() { return orderId; }
    public Long getDisputeId() { return disputeId; }
    public boolean isActive() { return active; }
    public String getReason() { return reason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getReleasedAt() { return releasedAt; }

    public void release() {
        this.active = false;
        this.releasedAt = LocalDateTime.now();
    }
}
