package tn.souktn.payment.client;

import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tn.souktn.payment.dto.InvoiceSummaryDto;
import tn.souktn.payment.entity.Invoice;
import tn.souktn.payment.entity.Payment;
import tn.souktn.payment.exception.DownstreamUnavailableException;
import tn.souktn.payment.exception.NotFoundException;
import tn.souktn.payment.service.PaymentService;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InvoiceGatewayTest {

    @Mock
    private PaymentService paymentService;

    @Mock
    private InvoiceClient invoiceClient;

    @InjectMocks
    private InvoiceGateway gateway;

    @Test
    void returnsSummaryFetchedThroughFeign() {
        InvoiceSummaryDto summary = new InvoiceSummaryDto("INV-ABC12345", "DRAFT", new BigDecimal("150.50"));
        when(paymentService.findById(1L)).thenReturn(paymentWithInvoice("INV-ABC12345"));
        when(invoiceClient.getByNumber("INV-ABC12345")).thenReturn(summary);

        assertEquals(summary, gateway.getInvoiceOfPayment(1L));
    }

    @Test
    void paymentWithoutInvoiceIsNotFound() {
        when(paymentService.findById(1L)).thenReturn(new Payment());

        assertThrows(NotFoundException.class, () -> gateway.getInvoiceOfPayment(1L));
    }

    @Test
    void feign404BecomesNotFound() {
        when(paymentService.findById(1L)).thenReturn(paymentWithInvoice("INV-X"));
        when(invoiceClient.getByNumber(anyString())).thenThrow(feignError(404));

        assertThrows(NotFoundException.class, () -> gateway.getInvoiceOfPayment(1L));
    }

    @Test
    void feignServerErrorBecomesUnavailable() {
        when(paymentService.findById(1L)).thenReturn(paymentWithInvoice("INV-X"));
        when(invoiceClient.getByNumber(anyString())).thenThrow(feignError(503));

        assertThrows(DownstreamUnavailableException.class, () -> gateway.getInvoiceOfPayment(1L));
    }

    private static Payment paymentWithInvoice(String number) {
        Invoice invoice = new Invoice();
        invoice.setInvoiceNumber(number);
        Payment payment = new Payment();
        payment.setInvoice(invoice);
        return payment;
    }

    private static FeignException feignError(int status) {
        Request request = Request.create(Request.HttpMethod.GET, "http://payment/api/invoices/number/x",
                Map.of(), null, StandardCharsets.UTF_8, null);
        Response response = Response.builder().status(status).reason("test").request(request).build();
        return FeignException.errorStatus("InvoiceClient#getByNumber", response);
    }
}
