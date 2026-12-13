package tn.souktn.dispute.dto;

import tn.souktn.dispute.entity.DisputeStatus;

import java.util.List;

/** Résultat de POST /api/disputes/{id}/auto-assess. */
public record AssessmentResult(Long disputeId,
                               AssessmentDecision decision,
                               List<String> reasons,
                               boolean applied,
                               DisputeStatus statusAfter) {
}
