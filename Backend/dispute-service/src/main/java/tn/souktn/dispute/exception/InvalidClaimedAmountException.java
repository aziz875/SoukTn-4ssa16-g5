package tn.souktn.dispute.exception;

import java.math.BigDecimal;

public class InvalidClaimedAmountException extends RuntimeException {

    public InvalidClaimedAmountException(BigDecimal claimed, BigDecimal orderTotal) {
        super("Le montant réclamé (" + claimed.stripTrailingZeros().toPlainString()
                + ") dépasse le total de la commande ("
                + orderTotal.stripTrailingZeros().toPlainString() + ")");
    }
}
