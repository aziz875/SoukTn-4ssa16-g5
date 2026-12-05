package tn.souktn.dispute.client;

/** Champs de la réponse du service order utiles aux litiges. */
public record OrderDto(Long id, String orderNumber, String userId, String status) {
}
