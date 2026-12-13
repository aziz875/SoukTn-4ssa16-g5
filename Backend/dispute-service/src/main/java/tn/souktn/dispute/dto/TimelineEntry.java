package tn.souktn.dispute.dto;

import java.time.LocalDateTime;

/** Une ligne de la chronologie d'un dossier de litige. */
public record TimelineEntry(LocalDateTime at, String source, String label) {
}
