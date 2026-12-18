package tn.souktn.dispute.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** Notification créée par le consommateur RabbitMQ (fonctionnalité asynchrone A2). */
@Entity
@Table(name = "dispute_notifications")
public class DisputeNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long disputeId;

    // CUSTOMER, VENDOR ou ADMIN
    @Column(nullable = false, length = 10)
    private String recipientType;

    // UUID string for CUSTOMER, numeric ID as string for VENDOR, "0" for ADMIN.
    @Column(nullable = false, length = 100)
    private String recipientId;

    @Column(nullable = false, length = 500)
    private String message;

    // Identifiant de l'événement RabbitMQ d'origine : sert à ignorer un message reçu deux fois
    @Column(length = 40)
    private String eventId;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public DisputeNotification() {
    }

    public DisputeNotification(Long disputeId, String recipientType, String recipientId, String message) {
        this(disputeId, recipientType, recipientId, message, null);
    }

    public DisputeNotification(Long disputeId, String recipientType, String recipientId, String message,
                               String eventId) {
        this.disputeId = disputeId;
        this.recipientType = recipientType;
        this.recipientId = recipientId;
        this.message = message;
        this.eventId = eventId;
    }

    public Long getId() { return id; }
    public Long getDisputeId() { return disputeId; }
    public String getRecipientType() { return recipientType; }
    public String getRecipientId() { return recipientId; }
    public String getMessage() { return message; }
    public String getEventId() { return eventId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
