package tn.souktn.dispute.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeStatus;

import java.time.LocalDateTime;
import java.util.List;

public interface DisputeRepository extends JpaRepository<Dispute, Long> {

    // Utilisé par l'escalade automatique (A3)
    List<Dispute> findByStatusAndCreatedAtBefore(DisputeStatus status, LocalDateTime limit);
}
