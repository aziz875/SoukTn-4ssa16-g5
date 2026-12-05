package tn.souktn.dispute.exception;

public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(Long orderId) {
        super("Commande introuvable avec l'id " + orderId);
    }
}
