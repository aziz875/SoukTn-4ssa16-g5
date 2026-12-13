package tn.souktn.dispute.exception;

import org.springframework.http.HttpStatus;

/** Règle métier non respectée : le code HTTP dépend de la règle (400, 409...). */
public class BusinessRuleException extends RuntimeException {

    private final HttpStatus status;

    public BusinessRuleException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
