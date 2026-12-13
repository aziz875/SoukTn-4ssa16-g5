package tn.souktn.dispute.dto;

import tn.souktn.dispute.client.HoldDto;
import tn.souktn.dispute.client.OrderDto;
import tn.souktn.dispute.client.PaymentDto;
import tn.souktn.dispute.client.RefundDto;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeNotification;

import java.util.List;

/**
 * Dossier complet d'un litige pour l'administrateur : données locales + order + delivery + payment.
 * Si un service distant est indisponible, la partie correspondante est vide et "warnings" l'explique.
 */
public record CaseFile(Dispute dispute,
                       OrderDto order,
                       List<DeliveryWithTracking> deliveries,
                       PaymentDto payment,
                       List<HoldDto> holds,
                       List<RefundDto> refunds,
                       List<DisputeNotification> notifications,
                       List<TimelineEntry> timeline,
                       List<String> warnings) {
}
