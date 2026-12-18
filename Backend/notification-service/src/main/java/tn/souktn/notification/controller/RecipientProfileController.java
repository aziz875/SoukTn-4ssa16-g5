package tn.souktn.notification.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.souktn.notification.dto.UserProfileResponse;
import tn.souktn.notification.service.UserProfileLookupService;

@RestController
@RequestMapping("/api/notifications/recipients")
@RequiredArgsConstructor
@Tag(name = "Notification Recipients", description = "Recipient profile lookup through the User Service.")
public class RecipientProfileController {
    private final UserProfileLookupService userProfileLookupService;

    @GetMapping("/{userId}")
    @Operation(summary = "Look up a recipient profile through Eureka and OpenFeign")
    public UserProfileResponse findRecipient(
            @PathVariable String userId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        return userProfileLookupService.findById(userId, authorization);
    }
}
