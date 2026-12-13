package tn.souktn.payment.client;

import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tn.souktn.payment.dto.InvoiceSummaryDto;
import tn.souktn.payment.entity.Invoice;
import tn.souktn.payment.entity.Payment;
import tn.souktn.payment.exception.DownstreamUnavailableException;
import tn.souktn.payment.exception.NotFoundException;
import tn.souktn.payment.service.PaymentService;

/**
 * Lit la facture d'un paiement via le client Feign (passe par l'API du même service).
 * Volontairement hors @Transactional : la transaction de lecture du paiement est terminée
 * avant l'appel HTTP, donc aucune connexion DB n'est retenue pendant l'attente.
 */
@Component
@RequiredArgsConstructor
public class InvoiceGateway {

    private final PaymentService paymentService;
    private final InvoiceClient invoiceClient;

    public InvoiceSummaryDto getInvoiceOfPayment(Long paymentId) {
        Payment payment = paymentService.findById(paymentId);
        Invoice invoice = payment.getInvoice();
        if (invoice == null || invoice.getInvoiceNumber() == null) {
            throw new NotFoundException("Aucune facture pour le paiement " + paymentId);
        }
        String number = invoice.getInvoiceNumber();
        try {
            return invoiceClient.getByNumber(number);
        } catch (FeignException.NotFound e) {
            throw new NotFoundException("Facture " + number + " introuvable");
        } catch (FeignException e) {
            // erreurs réseau, timeouts et 5xx (RetryableException étend FeignException)
            throw new DownstreamUnavailableException("Service facture indisponible");
        }
    }
}
