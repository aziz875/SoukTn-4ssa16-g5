package tn.souktn.notification.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import tn.souktn.notification.dto.UserProfileResponse;

@FeignClient(name = "USER", path = "/api/users")
public interface UserProfileClient {

    @GetMapping("/{userId}")
    UserProfileResponse findById(
            @PathVariable("userId") String userId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization);
}
