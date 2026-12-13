package tn.souktn.dispute.service;

import feign.FeignException;
import org.springframework.stereotype.Service;
import tn.souktn.dispute.client.DeliveryClient;
import tn.souktn.dispute.client.DeliveryDto;
import tn.souktn.dispute.client.HoldDto;
import tn.souktn.dispute.client.OrderClient;
import tn.souktn.dispute.client.OrderDto;
import tn.souktn.dispute.client.PaymentClient;
import tn.souktn.dispute.client.PaymentDto;
import tn.souktn.dispute.client.RefundDto;
import tn.souktn.dispute.client.TrackingEventDto;
import tn.souktn.dispute.dto.CaseFile;
import tn.souktn.dispute.dto.DeliveryWithTracking;
import tn.souktn.dispute.dto.TimelineEntry;
import tn.souktn.dispute.entity.Dispute;
import tn.souktn.dispute.entity.DisputeNotification;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

/**
 * S7 : dossier complet d'un litige pour l'administrateur.
 * Interroge en synchrone trois microservices (order, delivery, payment) et les assemble avec les données locales.
 * Tolérant aux pannes : si un service ne répond pas, le dossier est renvoyé sans cette partie,
 * avec un message dans "warnings" (au lieu d'échouer en 503).
 */
@Service
public class DisputeCaseFileService {

    private final DisputeService disputes;
    private final OrderClient orderClient;
    private final DeliveryClient deliveryClient;
    private final PaymentClient paymentClient;

    public DisputeCaseFileService(DisputeService disputes, OrderClient orderClient,
                                  DeliveryClient deliveryClient, PaymentClient paymentClient) {
        this.disputes = disputes;
        this.orderClient = orderClient;
        this.deliveryClient = deliveryClient;
        this.paymentClient = paymentClient;
    }

    public CaseFile build(Long disputeId) {
        Dispute dispute = disputes.findById(disputeId);
        Long orderId = dispute.getOrderId();
        List<String> warnings = new ArrayList<>();

        OrderDto order = call("order", warnings, () -> orderClient.findById(orderId), null);

        List<DeliveryDto> deliveries = call("delivery", warnings, () -> deliveryClient.findByOrderId(orderId), List.of());
        List<DeliveryWithTracking> deliveriesWithTracking = new ArrayList<>();
        for (DeliveryDto delivery : deliveries) {
            List<TrackingEventDto> events = call("delivery (suivi de la livraison " + delivery.id() + ")", warnings,
                    () -> deliveryClient.findTrackingEvents(delivery.id()), List.of());
            deliveriesWithTracking.add(new DeliveryWithTracking(delivery, events));
        }

        PaymentDto payment = call("payment", warnings, () -> paymentClient.findPaymentByOrderId(orderId), null);
        List<HoldDto> holds = call("payment (gels)", warnings, () -> paymentClient.findHoldsByOrder(orderId), List.of());
        List<RefundDto> refunds = call("payment (remboursements)", warnings,
                () -> paymentClient.findRefundsByDispute(disputeId), List.of());

        List<DisputeNotification> notifications = disputes.findNotifications(disputeId);

        return new CaseFile(dispute, order, deliveriesWithTracking, payment, holds, refunds, notifications,
                timeline(dispute, deliveriesWithTracking, holds, notifications), warnings);
    }

    private List<TimelineEntry> timeline(Dispute dispute, List<DeliveryWithTracking> deliveries,
                                         List<HoldDto> holds, List<DisputeNotification> notifications) {
        List<TimelineEntry> entries = new ArrayList<>();
        entries.add(new TimelineEntry(dispute.getCreatedAt(), "dispute",
                "Litige ouvert (" + dispute.getReasonType() + ")"));
        if (dispute.getReminderSentAt() != null) {
            entries.add(new TimelineEntry(dispute.getReminderSentAt(), "dispute", "Rappel envoyé au vendeur"));
        }
        if (dispute.getVendorRespondedAt() != null) {
            entries.add(new TimelineEntry(dispute.getVendorRespondedAt(), "dispute", "Réponse du vendeur"));
        }
        for (DeliveryWithTracking d : deliveries) {
            for (TrackingEventDto e : d.trackingEvents()) {
                entries.add(new TimelineEntry(e.eventTime(), "delivery",
                        "Livraison " + e.status() + (e.location() != null ? " (" + e.location() + ")" : "")));
            }
        }
        for (HoldDto hold : holds) {
            if (hold.disputeId() != null && hold.disputeId().equals(dispute.getId())) {
                entries.add(new TimelineEntry(hold.createdAt(), "payment", "Paiement gelé"));
                if (hold.releasedAt() != null) {
                    entries.add(new TimelineEntry(hold.releasedAt(), "payment", "Paiement dégelé"));
                }
            }
        }
        for (DisputeNotification n : notifications) {
            entries.add(new TimelineEntry(n.getCreatedAt(), "notification",
                    n.getRecipientType() + " notifié : " + n.getMessage()));
        }
        entries.removeIf(e -> e.at() == null);
        entries.sort(Comparator.comparing(TimelineEntry::at));
        return entries;
    }

    private <T> T call(String service, List<String> warnings, Supplier<T> action, T fallback) {
        try {
            return action.get();
        } catch (FeignException.NotFound ex) {
            warnings.add(service + " : aucune donnée trouvée");
            return fallback;
        } catch (FeignException ex) {
            warnings.add(service + " : service indisponible (" + ex.status() + ")");
            return fallback;
        }
    }
}
