package tn.souktn.dispute.client;

import java.time.LocalDateTime;

/** Étape du suivi d'une livraison (service delivery). */
public record TrackingEventDto(Long id, String status, String location, String notes, LocalDateTime eventTime) {
}
