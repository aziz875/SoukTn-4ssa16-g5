package tn.souktn.dispute.client;

/** Champs de la réponse du service delivery utiles aux litiges. */
public record DeliveryDto(Long id, Long orderId, String status) {
}
