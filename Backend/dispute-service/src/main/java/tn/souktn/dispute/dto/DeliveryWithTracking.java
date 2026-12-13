package tn.souktn.dispute.dto;

import tn.souktn.dispute.client.DeliveryDto;
import tn.souktn.dispute.client.TrackingEventDto;

import java.util.List;

/** Une livraison avec son historique de suivi. */
public record DeliveryWithTracking(DeliveryDto delivery, List<TrackingEventDto> trackingEvents) {
}
