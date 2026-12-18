package tn.souktn.dispute.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "disputes")
public class Dispute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Références vers les autres microservices (pas de clé étrangère : une base par service)
    @NotNull(message = "orderId est obligatoire")
    @Column(nullable = false)
    private Long orderId;

    @NotNull(message = "customerId est obligatoire")
    @Column(nullable = false, length = 100)
    private String customerId;

    @NotNull(message = "vendorId est obligatoire")
    @Column(nullable = false)
    private Long vendorId;

    // Litige sur un article précis de la commande (optionnel). Absent = litige sur toute la commande.
    private Long orderItemId;

    // Nombre d'unités contestées pour cet article (par défaut : toute la quantité commandée)
    private Integer itemQuantity;

    @NotBlank(message = "reason est obligatoire")
    @Size(max = 100)
    @Column(nullable = false, length = 100)
    private String reason;

    @Size(max = 2000)
    @Column(length = 2000)
    private String description;

    // Montant réclamé par le client. Si absent, Dispute prend le total de la commande (ou de l'article) via Order.
    @Positive(message = "claimedAmount doit être supérieur à 0")
    @Column(precision = 12, scale = 3)
    private BigDecimal claimedAmount;

    // Motif normalisé (obligatoire à la création, contrôlé dans le service : voir règle S3)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DisputeReasonType reasonType;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private DisputePriority priority = DisputePriority.NORMAL;

    // Remboursement créé dans le service payment quand le litige est accepté (règle S4)
    private Long refundId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DisputeStatus status = DisputeStatus.OPEN;

    // Statut avant la demande de remboursement : restauré si payment échoue (compensation)
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private DisputeStatus statusBeforeRefund;

    // Réponse du vendeur (POST /{id}/vendor-response)
    @Column(length = 2000)
    private String vendorResponse;

    private LocalDateTime vendorRespondedAt;

    // Rempli quand le rappel au vendeur a été envoyé (évite les rappels en double)
    private LocalDateTime reminderSentAt;

    // Explication de la dernière décision automatique ou événement (livraison confirmée, auto-assess...)
    @Column(length = 500)
    private String resolutionNote;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
        if (this.status == null) {
            this.status = DisputeStatus.OPEN;
        }
        if (this.priority == null) {
            this.priority = DisputePriority.NORMAL;
        }
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }

    public String getCustomerId() { return customerId; }
    public void setCustomerId(String customerId) { this.customerId = customerId; }

    public Long getVendorId() { return vendorId; }
    public void setVendorId(Long vendorId) { this.vendorId = vendorId; }

    public Long getOrderItemId() { return orderItemId; }
    public void setOrderItemId(Long orderItemId) { this.orderItemId = orderItemId; }

    public Integer getItemQuantity() { return itemQuantity; }
    public void setItemQuantity(Integer itemQuantity) { this.itemQuantity = itemQuantity; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public BigDecimal getClaimedAmount() { return claimedAmount; }
    public void setClaimedAmount(BigDecimal claimedAmount) { this.claimedAmount = claimedAmount; }

    public DisputeReasonType getReasonType() { return reasonType; }
    public void setReasonType(DisputeReasonType reasonType) { this.reasonType = reasonType; }

    public DisputePriority getPriority() { return priority; }
    public void setPriority(DisputePriority priority) { this.priority = priority; }

    public Long getRefundId() { return refundId; }
    public void setRefundId(Long refundId) { this.refundId = refundId; }

    public DisputeStatus getStatus() { return status; }
    public void setStatus(DisputeStatus status) { this.status = status; }

    public DisputeStatus getStatusBeforeRefund() { return statusBeforeRefund; }
    public void setStatusBeforeRefund(DisputeStatus statusBeforeRefund) { this.statusBeforeRefund = statusBeforeRefund; }

    public String getVendorResponse() { return vendorResponse; }
    public void setVendorResponse(String vendorResponse) { this.vendorResponse = vendorResponse; }

    public LocalDateTime getVendorRespondedAt() { return vendorRespondedAt; }
    public void setVendorRespondedAt(LocalDateTime vendorRespondedAt) { this.vendorRespondedAt = vendorRespondedAt; }

    public LocalDateTime getReminderSentAt() { return reminderSentAt; }
    public void setReminderSentAt(LocalDateTime reminderSentAt) { this.reminderSentAt = reminderSentAt; }

    public String getResolutionNote() { return resolutionNote; }
    public void setResolutionNote(String resolutionNote) { this.resolutionNote = resolutionNote; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
