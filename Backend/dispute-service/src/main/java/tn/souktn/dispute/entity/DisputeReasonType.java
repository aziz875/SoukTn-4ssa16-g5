package tn.souktn.dispute.entity;

/**
 * Motif normalisé d'un litige (règle S3, contrôlée avec le statut de la livraison).
 * NOT_RECEIVED : colis non reçu, accepté seulement si la livraison n'est pas DELIVERED.
 * DEFECTIVE : produit défectueux, accepté seulement si la livraison est DELIVERED.
 */
public enum DisputeReasonType {
    NOT_RECEIVED,
    DEFECTIVE
}
