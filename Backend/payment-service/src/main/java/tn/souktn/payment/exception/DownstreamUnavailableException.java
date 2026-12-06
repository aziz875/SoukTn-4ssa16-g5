package tn.souktn.payment.exception;

public class DownstreamUnavailableException extends RuntimeException {
    public DownstreamUnavailableException(String message) { super(message); }
}
