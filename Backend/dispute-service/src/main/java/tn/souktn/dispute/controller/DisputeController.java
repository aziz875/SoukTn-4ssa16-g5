package tn.souktn.dispute.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeNotification;
import tn.souktn.dispute.service.DisputeService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/disputes")
public class DisputeController {

    private final DisputeService service;

    public DisputeController(DisputeService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<Dispute> create(@Valid @RequestBody Dispute dispute) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dispute));
    }

    @GetMapping
    public List<Dispute> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public Dispute findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @PutMapping("/{id}")
    public Dispute update(@PathVariable Long id, @Valid @RequestBody Dispute dispute) {
        return service.update(id, dispute);
    }

    // S4 : accepted=true crée un remboursement dans payment, accepted=false rejette le litige
    @PostMapping("/{id}/resolve")
    public Dispute resolve(@PathVariable Long id, @RequestParam boolean accepted) {
        return service.resolve(id, accepted);
    }

    // A3 : déclenche tout de suite l'escalade (elle tourne aussi toute seule à intervalle régulier)
    @PostMapping("/escalate-overdue")
    public Map<String, Integer> escalateOverdue() {
        return Map.of("escalated", service.escalateOverdue());
    }

    // A2 : notifications reçues par le client et le vendeur pour ce litige
    @GetMapping("/{id}/notifications")
    public List<DisputeNotification> notifications(@PathVariable Long id) {
        return service.findNotifications(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
