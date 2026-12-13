package tn.souktn.dispute.exception;

/** Un microservice appelé (delivery, payment...) ne répond pas : réponse 503. */
public class RemoteServiceUnavailableException extends RuntimeException {

    public RemoteServiceUnavailableException(String service, Throwable cause) {
        super("Le service " + service + " est indisponible, réessayez plus tard", cause);
    }
}
