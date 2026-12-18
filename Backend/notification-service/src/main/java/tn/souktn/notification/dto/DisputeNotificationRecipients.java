package tn.souktn.notification.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DisputeNotificationRecipients(String customerId, Long vendorId) {
}
