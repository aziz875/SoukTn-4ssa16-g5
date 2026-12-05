package tn.souktn.dispute.exception;

public class OrderServiceUnavailableException extends RuntimeException {

    public OrderServiceUnavailableException(Throwable cause) {
        super("Le service order est indisponible, réessayez plus tard", cause);
    }
}
