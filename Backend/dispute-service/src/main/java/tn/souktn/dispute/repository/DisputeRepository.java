package tn.souktn.dispute.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeReasonType;
import tn.souktn.dispute.entity.DisputeStatus;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface DisputeRepository extends JpaRepository<Dispute, Long> {

    // Utilisé par l'escalade automatique (A3)
    List<Dispute> findByStatusAndCreatedAtBefore(DisputeStatus status, LocalDateTime limit);

    // Rappel au vendeur avant l'escalade (A5) : litiges OPEN sans rappel déjà envoyé
    List<Dispute> findByStatusAndReminderSentAtIsNullAndCreatedAtBefore(DisputeStatus status, LocalDateTime limit);

    // Doublons à la création + réaction aux événements de livraison (A4)
    List<Dispute> findByOrderIdAndStatusIn(Long orderId, Collection<DisputeStatus> statuses);

    List<Dispute> findByOrderIdAndReasonTypeAndStatusIn(Long orderId, DisputeReasonType reasonType,
                                                        Collection<DisputeStatus> statuses);

    // Statistiques et blocage d'un vendeur
    List<Dispute> findByVendorId(Long vendorId);

    List<Dispute> findByVendorIdAndStatusIn(Long vendorId, Collection<DisputeStatus> statuses);

    List<Dispute> findByCustomerId(String customerId);

    // Détection de clients à risque (évaluation automatique)
    long countByCustomerIdAndStatus(String customerId, DisputeStatus status);
}
