package tn.souktn.payment.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.souktn.payment.entity.PaymentHold;
import tn.souktn.payment.service.PaymentHoldService;

import java.util.List;

@RestController
@RequestMapping("/api/payments/holds")
@RequiredArgsConstructor
@Tag(name = "Payment Holds", description = "Paiements gelés pendant un litige (créés via RabbitMQ)")
public class PaymentHoldController {

    private final PaymentHoldService service;

    @GetMapping
    @Operation(summary = "Liste des gels de paiement")
    public List<PaymentHold> findAll() {
        return service.findAll();
    }

    @GetMapping("/order/{orderId}")
    @Operation(summary = "Gels de paiement d'une commande")
    public List<PaymentHold> findByOrderId(@PathVariable Long orderId) {
        return service.findByOrderId(orderId);
    }
}
