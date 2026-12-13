package tn.souktn.dispute.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.souktn.dispute.entity.DisputeNotification;

import java.util.List;

public interface DisputeNotificationRepository extends JpaRepository<DisputeNotification, Long> {

    List<DisputeNotification> findByDisputeIdOrderByIdAsc(Long disputeId);
}
