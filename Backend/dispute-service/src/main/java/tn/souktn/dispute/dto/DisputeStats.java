package tn.souktn.dispute.dto;

import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/** Statistiques des litiges d'un vendeur ou d'un client. rejectionRate porte sur les litiges clôturés (0 à 1). */
public record DisputeStats(String id, long total, long active, long resolved, long rejected,
                           double rejectionRate, BigDecimal refundedAmount) {

    public static DisputeStats of(String id, List<Dispute> disputes) {
        long resolved = disputes.stream().filter(d -> d.getStatus() == DisputeStatus.RESOLVED).count();
        long rejected = disputes.stream().filter(d -> d.getStatus() == DisputeStatus.REJECTED).count();
        BigDecimal refunded = disputes.stream()
                .filter(d -> d.getStatus() == DisputeStatus.RESOLVED)
                .map(Dispute::getClaimedAmount)
                .filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        long closed = resolved + rejected;
        return new DisputeStats(id, disputes.size(), disputes.size() - closed, resolved, rejected,
                closed == 0 ? 0 : (double) rejected / closed, refunded);
    }
}
