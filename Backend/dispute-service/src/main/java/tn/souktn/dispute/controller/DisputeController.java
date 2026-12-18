package tn.souktn.dispute.controller;

import io.swagger.v3.oas.annotations.Operation;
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
import tn.souktn.dispute.dto.AssessmentResult;
import tn.souktn.dispute.dto.CaseFile;
import tn.souktn.dispute.dto.DisputeStats;
import tn.souktn.dispute.dto.VendorResponseRequest;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeNotification;
import tn.souktn.dispute.service.DisputeAssessmentService;
import tn.souktn.dispute.service.DisputeCaseFileService;
import tn.souktn.dispute.service.DisputeService;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/disputes")
public class DisputeController {

    private final DisputeService service;
    private final DisputeCaseFileService caseFileService;
    private final DisputeAssessmentService assessmentService;

    public DisputeController(DisputeService service,
                             DisputeCaseFileService caseFileService,
                             DisputeAssessmentService assessmentService) {
        this.service = service;
        this.caseFileService = caseFileService;
        this.assessmentService = assessmentService;
    }

    @Operation(tags = "Dispute Management", summary = "Open a dispute")
    @PostMapping
    public ResponseEntity<Dispute> create(@Valid @RequestBody Dispute dispute) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(dispute));
    }

    @Operation(tags = "Dispute Management", summary = "Get all disputes")
    @GetMapping
    public List<Dispute> findAll() {
        return service.findAll();
    }

    @Operation(tags = "Dispute Management", summary = "Get dispute by ID")
    @GetMapping("/{id}")
    public Dispute findById(@PathVariable Long id) {
        return service.findById(id);
    }

    @Operation(tags = "Dispute Management", summary = "Update a dispute")
    @PutMapping("/{id}")
    public Dispute update(@PathVariable Long id, @Valid @RequestBody Dispute dispute) {
        return service.update(id, dispute);
    }

    // S4 : accepted=true crée un remboursement dans payment, accepted=false rejette le litige
    @Operation(tags = "Dispute Actions", summary = "Accept (refund) or reject a dispute")
    @PostMapping("/{id}/resolve")
    public Dispute resolve(@PathVariable Long id, @RequestParam boolean accepted) {
        return service.resolve(id, accepted);
    }

    // S6 : le vendeur répond au litige (OPEN ou ESCALATED -> UNDER_REVIEW)
    @Operation(tags = "Dispute Actions", summary = "Vendor response to a dispute")
    @PostMapping("/{id}/vendor-response")
    public Dispute vendorResponse(
            @PathVariable Long id, @Valid @RequestBody VendorResponseRequest request) {
        return service.vendorRespond(id, request.vendorId(), request.message());
    }

    // S7 : dossier complet (order + delivery + payment + notifications + chronologie)
    @Operation(tags = "Dispute Insights", summary = "Get the full case file of a dispute")
    @GetMapping("/{id}/case-file")
    public CaseFile caseFile(@PathVariable Long id) {
        return caseFileService.build(id);
    }

    // S8 : évaluation automatique ; apply=false (défaut) = simple recommandation, apply=true = décision appliquée
    @Operation(tags = "Dispute Actions", summary = "Assess a dispute automatically")
    @PostMapping("/{id}/auto-assess")
    public AssessmentResult autoAssess(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean apply) {
        return assessmentService.assess(id, apply);
    }

    // A3 : déclenche tout de suite l'escalade (elle tourne aussi toute seule à intervalle régulier)
    @Operation(tags = "Dispute Actions", summary = "Escalate overdue disputes now")
    @PostMapping("/escalate-overdue")
    public Map<String, Integer> escalateOverdue() {
        return Map.of("escalated", service.escalateOverdue());
    }

    // A5 : déclenche tout de suite les rappels aux vendeurs (aussi exécutés par le job planifié)
    @Operation(tags = "Dispute Actions", summary = "Send vendor reminders now")
    @PostMapping("/remind-overdue")
    public Map<String, Integer> remindOverdue() {
        return Map.of("reminded", service.remindVendors());
    }

    // A2 : notifications reçues par le client, le vendeur et l'admin pour ce litige
    @Operation(tags = "Dispute Insights", summary = "Get the notifications of a dispute")
    @GetMapping("/{id}/notifications")
    public List<DisputeNotification> notifications(@PathVariable Long id) {
        return service.findNotifications(id);
    }

    @Operation(tags = "Dispute Insights", summary = "Get dispute statistics of a vendor")
    @GetMapping("/vendor/{vendorId}/stats")
    public DisputeStats vendorStats(@PathVariable Long vendorId) {
        return service.vendorStats(vendorId);
    }

    @Operation(tags = "Dispute Insights", summary = "Get dispute statistics of a customer")
    @GetMapping("/customer/{customerId}/stats")
    public DisputeStats customerStats(@PathVariable String customerId) {
        return service.customerStats(customerId);
    }

    @Operation(tags = "Dispute Insights", summary = "Get dispute history of a customer")
    @GetMapping("/customer/{customerId}/history")
    public List<Dispute> customerHistory(@PathVariable String customerId) {
        return service.customerHistory(customerId);
    }

    @Operation(tags = "Dispute Management", summary = "Delete a dispute")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

}
