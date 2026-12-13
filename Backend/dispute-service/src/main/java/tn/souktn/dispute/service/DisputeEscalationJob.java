package tn.souktn.dispute.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * A3 + A5 : vérifie régulièrement les litiges OPEN restés sans réponse.
 * D'abord le rappel au vendeur (événement RabbitMQ dispute.reminder), puis l'escalade quand le délai est dépassé.
 */
@Component
public class DisputeEscalationJob {

    private static final Logger log = LoggerFactory.getLogger(DisputeEscalationJob.class);

    private final DisputeService service;

    public DisputeEscalationJob(DisputeService service) {
        this.service = service;
    }

    @Scheduled(fixedDelayString = "${dispute.escalation.check-interval:PT1M}",
            initialDelayString = "${dispute.escalation.check-interval:PT1M}")
    public void escalateOverdueDisputes() {
        int reminded = service.remindVendors();
        if (reminded > 0) {
            log.info("Rappel vendeur : {} litige(s) en attente de réponse", reminded);
        }
        int count = service.escalateOverdue();
        if (count > 0) {
            log.info("Escalade automatique : {} litige(s) passé(s) en ESCALATED", count);
        }
    }
}
