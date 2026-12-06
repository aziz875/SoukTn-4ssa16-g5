package tn.souktn.payment.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.souktn.payment.entity.*;
import tn.souktn.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Données de démonstration du service paiement.
 * Couvre toutes les classes (Payment, Invoice, InvoiceLine, Refund) et toutes les valeurs des enums.
 * Relations : Payment 1-1 Invoice, Invoice 1-N InvoiceLine, Payment 1-N Refund.
 * Les identifiants des autres services (orderId, userId, productId, shopId, disputeId) sont de simples valeurs.
 */
@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner seedPayments(PaymentRepository repository) {
        return args -> {
            // Données de départ insérées une seule fois : si la table contient déjà des paiements,
            // on ne touche à rien, donc les modifications et suppressions faites ensuite restent en base.
            if (repository.count() > 0) return;
            repository.saveAll(seedData());
        };
    }

    static List<Payment> seedData() {
        // 1001 : en attente, facture brouillon avec 2 lignes
        Payment p1 = payment(1001L, "client-123", "150.500", PaymentMethod.CARD, PaymentStatus.PENDING);
        p1.setInvoice(invoice("INV-0001", InvoiceStatus.DRAFT,
                line(1L, 10L, "Chéchia traditionnelle", "45.500", 2),
                line(2L, 11L, "Huile d'olive 1L", "59.500", 1)));

        // 1002 : payé, facture émise, un remboursement demandé mais pas encore traité
        Payment p2 = payment(1002L, "client-456", "89.000", PaymentMethod.WALLET, PaymentStatus.COMPLETED);
        p2.setProviderRef("KONNECT-TEST-0002");
        p2.setInvoice(issued(invoice("INV-0002", InvoiceStatus.ISSUED,
                line(3L, 12L, "Poterie de Nabeul", "89.000", 1))));
        p2.getRefunds().add(refund(502L, "20.000", "Retard de livraison", RefundStatus.PENDING));

        // 1003 : remboursé partiellement après un litige ; un 2e remboursement a échoué (ne compte pas)
        Payment p3 = payment(1003L, "client-123", "120.000", PaymentMethod.CARD, PaymentStatus.PARTIALLY_REFUNDED);
        p3.setInvoice(issued(invoice("INV-0003", InvoiceStatus.ISSUED,
                line(4L, 10L, "Tapis berbère", "120.000", 1))));
        p3.getRefunds().add(refund(501L, "40.000", "Produit abîmé à la livraison", RefundStatus.COMPLETED));
        p3.getRefunds().add(refund(503L, "30.000", "Échec du remboursement bancaire", RefundStatus.FAILED));

        // 1004 : paiement refusé, facture annulée
        Payment p4 = payment(1004L, "client-789", "64.000", PaymentMethod.CARD, PaymentStatus.FAILED);
        p4.setFailureReason("Carte refusée");
        p4.setInvoice(invoice("INV-0004", InvoiceStatus.CANCELLED,
                line(5L, 12L, "Savon d'Alep", "32.000", 2)));

        // 1005 : paiement annulé avant facturation : la facture est optionnelle
        Payment p5 = payment(1005L, "client-789", "35.000", PaymentMethod.WALLET, PaymentStatus.CANCELLED);

        // 1006 : remboursé en totalité, facture avec des produits de deux boutiques
        Payment p6 = payment(1006L, "client-456", "75.000", PaymentMethod.CARD, PaymentStatus.REFUNDED);
        p6.setProviderRef("KONNECT-TEST-0006");
        p6.setInvoice(issued(invoice("INV-0005", InvoiceStatus.ISSUED,
                line(6L, 10L, "Bougie artisanale", "25.000", 1),
                line(7L, 11L, "Panier en palmier", "25.000", 2))));
        p6.getRefunds().add(refund(504L, "75.000", "Commande non conforme", RefundStatus.COMPLETED));

        return List.of(p1, p2, p3, p4, p5, p6);
    }

    private static Payment payment(Long orderId, String userId, String amount,
                                   PaymentMethod method, PaymentStatus status) {
        Payment p = new Payment();
        p.setOrderId(orderId);
        p.setUserId(userId);
        p.setAmount(new BigDecimal(amount));
        p.setMethod(method);
        p.setStatus(status);
        return p;
    }

    private static Invoice invoice(String number, InvoiceStatus status, InvoiceLine... lines) {
        Invoice i = new Invoice();
        i.setInvoiceNumber(number);
        i.setStatus(status);
        i.getLines().addAll(List.of(lines));
        return i;
    }

    private static Invoice issued(Invoice invoice) {
        invoice.setIssuedAt(LocalDateTime.now());
        return invoice;
    }

    private static InvoiceLine line(Long productId, Long shopId, String name, String price, int qty) {
        InvoiceLine l = new InvoiceLine();
        l.setProductId(productId);
        l.setShopId(shopId);
        l.setProductName(name);
        l.setUnitPrice(new BigDecimal(price));
        l.setQuantity(qty);
        return l;
    }

    private static Refund refund(Long disputeId, String amount, String reason, RefundStatus status) {
        Refund r = new Refund();
        r.setDisputeId(disputeId);
        r.setAmount(new BigDecimal(amount));
        r.setReason(reason);
        r.setStatus(status);
        return r;
    }
}
