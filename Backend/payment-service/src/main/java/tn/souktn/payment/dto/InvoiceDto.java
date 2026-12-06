package tn.souktn.payment.dto;

import tn.souktn.payment.entity.Invoice;
import tn.souktn.payment.entity.InvoiceStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Vue publique d'une facture : pas d'id interne, pas de lignes (productId, shopId, prix unitaires).
 * Le total est calculé ici, à partir des lignes, pour que les lignes ne sortent pas du service.
 */
public record InvoiceDto(
        String invoiceNumber,
        InvoiceStatus status,
        LocalDateTime issuedAt,
        BigDecimal total
) {
    public static InvoiceDto from(Invoice invoice) {
        BigDecimal total = invoice.getLines().stream()
                .map(line -> line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new InvoiceDto(invoice.getInvoiceNumber(), invoice.getStatus(), invoice.getIssuedAt(), total);
    }
}
