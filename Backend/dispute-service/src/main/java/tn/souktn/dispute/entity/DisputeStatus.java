package tn.souktn.dispute.entity;

/**
 * Cycle de vie d'un litige.
 * OPEN : ouvert, le vendeur n'a pas encore répondu.
 * UNDER_REVIEW : en cours d'examen.
 * ESCALATED : escaladé automatiquement (resté OPEN trop longtemps).
 * RESOLVED : accepté (remboursement créé). REJECTED : refusé.
 */
public enum DisputeStatus {
    OPEN,
    UNDER_REVIEW,
    ESCALATED,
    RESOLVED,
    REJECTED
}
