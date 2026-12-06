package tn.souktn.payment.config;

import org.junit.jupiter.api.Test;
import tn.souktn.payment.entity.*;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class DataInitializerTest {

    private final List<Payment> payments = DataInitializer.seedData();

    @Test
    void everyPaymentStatusIsCovered() {
        Set<PaymentStatus> seen = payments.stream().map(Payment::getStatus).collect(Collectors.toSet());
        assertEquals(EnumSet.allOf(PaymentStatus.class), seen);
    }

    @Test
    void everyInvoiceAndRefundStatusIsCovered() {
        Set<InvoiceStatus> invoices = payments.stream().map(Payment::getInvoice)
                .filter(i -> i != null).map(Invoice::getStatus).collect(Collectors.toSet());
        Set<RefundStatus> refunds = payments.stream().flatMap(p -> p.getRefunds().stream())
                .map(Refund::getStatus).collect(Collectors.toSet());
        assertEquals(EnumSet.allOf(InvoiceStatus.class), invoices);
        assertEquals(EnumSet.allOf(RefundStatus.class), refunds);
    }

    @Test
    void bothPaymentMethodsAreCovered() {
        Set<PaymentMethod> seen = payments.stream().map(Payment::getMethod).collect(Collectors.toSet());
        assertEquals(EnumSet.allOf(PaymentMethod.class), seen);
    }

    @Test
    void orderIdsAndInvoiceNumbersAreUnique() {
        assertEquals(payments.size(), payments.stream().map(Payment::getOrderId).distinct().count());
        List<String> numbers = payments.stream().map(Payment::getInvoice)
                .filter(i -> i != null).map(Invoice::getInvoiceNumber).toList();
        assertEquals(numbers.size(), numbers.stream().distinct().count());
    }

    @Test
    void invoiceTotalMatchesPaymentAmount() {
        for (Payment p : payments) {
            if (p.getInvoice() == null) continue;
            BigDecimal total = p.getInvoice().getLines().stream()
                    .map(l -> l.getUnitPrice().multiply(BigDecimal.valueOf(l.getQuantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertEquals(0, p.getAmount().compareTo(total), "total facture != montant pour la commande " + p.getOrderId());
            assertFalse(p.getInvoice().getLines().isEmpty());
        }
    }

    @Test
    void issuedInvoicesHaveAnIssueDate() {
        payments.stream().map(Payment::getInvoice)
                .filter(i -> i != null && i.getStatus() == InvoiceStatus.ISSUED)
                .forEach(i -> assertNotNull(i.getIssuedAt(), i.getInvoiceNumber()));
    }

    @Test
    void refundsAreConsistentWithPaymentStatus() {
        for (Payment p : payments) {
            BigDecimal completed = p.getRefunds().stream()
                    .filter(r -> r.getStatus() == RefundStatus.COMPLETED)
                    .map(Refund::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            assertTrue(completed.compareTo(p.getAmount()) <= 0, "remboursé > payé pour " + p.getOrderId());
            switch (p.getStatus()) {
                case REFUNDED -> assertEquals(0, completed.compareTo(p.getAmount()));
                case PARTIALLY_REFUNDED -> assertTrue(completed.signum() > 0 && completed.compareTo(p.getAmount()) < 0);
                case PENDING, FAILED, CANCELLED -> assertTrue(p.getRefunds().isEmpty());
                default -> { }
            }
        }
    }

    @Test
    void failedPaymentHasAReasonAndCancelledOneHasNoInvoice() {
        Payment failed = payments.stream().filter(p -> p.getStatus() == PaymentStatus.FAILED).findFirst().orElseThrow();
        assertNotNull(failed.getFailureReason());
        Payment cancelled = payments.stream().filter(p -> p.getStatus() == PaymentStatus.CANCELLED).findFirst().orElseThrow();
        assertNull(cancelled.getInvoice());
    }
}
