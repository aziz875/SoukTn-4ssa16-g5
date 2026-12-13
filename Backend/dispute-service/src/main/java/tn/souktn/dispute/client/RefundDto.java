package tn.souktn.dispute.client;

import java.math.BigDecimal;

/** Remboursement renvoyé par le service payment. */
public record RefundDto(Long id, Long disputeId, BigDecimal amount, String status) {
}
