package tn.souktn.payment.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;

/**
 * Ce que le service paiement retient d'une facture (côté consommateur).
 * Le statut est un String pour ne pas dépendre de l'enum InvoiceStatus du service facture.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record InvoiceSummaryDto(
        String invoiceNumber,
        String status,
        BigDecimal total
) {
}
