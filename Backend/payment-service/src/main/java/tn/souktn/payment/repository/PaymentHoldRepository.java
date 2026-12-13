package tn.souktn.payment.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.souktn.payment.entity.PaymentHold;

import java.util.List;

public interface PaymentHoldRepository extends JpaRepository<PaymentHold, Long> {

    boolean existsByOrderIdAndActiveTrue(Long orderId);

    boolean existsByDisputeIdAndActiveTrue(Long disputeId);

    List<PaymentHold> findByDisputeIdAndActiveTrue(Long disputeId);

    List<PaymentHold> findByOrderId(Long orderId);
}
