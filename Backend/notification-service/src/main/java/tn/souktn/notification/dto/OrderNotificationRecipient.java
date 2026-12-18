package tn.souktn.notification.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OrderNotificationRecipient(String userId, String orderNumber) {
}
