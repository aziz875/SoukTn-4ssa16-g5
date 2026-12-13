package tn.souktn.dispute.client;

import java.math.BigDecimal;

/** Corps de la création d'un remboursement dans le service payment. */
public record RefundRequest(Long disputeId, BigDecimal amount, String reason) {
}
