package tn.souktn.dispute.entity;

/**
 * Cycle de vie d'un litige (petite machine à états).
 *
 * OPEN         : ouvert, le vendeur n'a pas encore répondu.
 * UNDER_REVIEW : en cours d'examen (le vendeur a répondu, ou une vérification est nécessaire).
 * ESCALATED    : escaladé automatiquement (resté OPEN trop longtemps).
 * RESOLVING    : accepté, remboursement demandé à payment (saga en cours).
 * RESOLVED     : remboursé. REJECTED : refusé.
 *
 * Transitions autorisées :
 *   OPEN         -> UNDER_REVIEW, ESCALATED, RESOLVING, REJECTED
 *   UNDER_REVIEW -> ESCALATED, RESOLVING, REJECTED
 *   ESCALATED    -> UNDER_REVIEW, RESOLVING, REJECTED
 *   RESOLVING    -> aucune action manuelle : seule la réponse de payment le fait avancer
 *   RESOLVED, REJECTED : états finaux
 */
public enum DisputeStatus {
    OPEN,
    UNDER_REVIEW,
    ESCALATED,
    RESOLVING,
    RESOLVED,
    REJECTED;

    public boolean canTransitionTo(DisputeStatus next) {
        if (next == null || next == this) {
            return false;
        }
        return switch (this) {
            case OPEN -> true;
            case UNDER_REVIEW -> next == ESCALATED || next == RESOLVING || next == REJECTED;
            case ESCALATED -> next == UNDER_REVIEW || next == RESOLVING || next == REJECTED;
            case RESOLVING, RESOLVED, REJECTED -> false;
        };
    }

    public boolean isClosed() {
        return this == RESOLVED || this == REJECTED;
    }
}
