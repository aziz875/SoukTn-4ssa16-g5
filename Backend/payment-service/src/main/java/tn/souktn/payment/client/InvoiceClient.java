package tn.souktn.payment.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.souktn.payment.dto.InvoiceSummaryDto;

/**
 * Client Feign vers les endpoints de ce même service (payment).
 * Le nom vient de spring.application.name : Feign passe par Eureka, sans URL en dur.
 * L'appel vers soi-même est voulu : il illustre OpenFeign tant que les factures restent dans ce service.
 */
@FeignClient(name = "${spring.application.name}", contextId = "invoiceClient")
public interface InvoiceClient {

    @GetMapping("/api/invoices/number/{invoiceNumber}")
    InvoiceSummaryDto getByNumber(@PathVariable("invoiceNumber") String invoiceNumber);
}
