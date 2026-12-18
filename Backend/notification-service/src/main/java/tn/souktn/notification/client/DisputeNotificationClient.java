package tn.souktn.notification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import tn.souktn.notification.dto.DisputeNotificationRecipients;

@FeignClient(name = "DISPUTE", path = "/api/disputes")
public interface DisputeNotificationClient {

    @GetMapping("/{disputeId}")
    DisputeNotificationRecipients findRecipients(@PathVariable("disputeId") Long disputeId);
}
