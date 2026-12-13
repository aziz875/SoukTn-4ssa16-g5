package tn.souktn.dispute.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** A3 : vérifie régulièrement les litiges OPEN restés sans réponse et les escalade. */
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
        int count = service.escalateOverdue();
        if (count > 0) {
            log.info("Escalade automatique : {} litige(s) passé(s) en ESCALATED", count);
        }
    }
}
