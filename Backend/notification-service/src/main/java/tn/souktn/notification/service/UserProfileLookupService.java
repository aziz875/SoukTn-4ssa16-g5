package tn.souktn.notification.service;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import tn.souktn.notification.client.UserProfileClient;
import tn.souktn.notification.dto.UserProfileResponse;
import tn.souktn.notification.exception.BadGatewayException;
import tn.souktn.notification.exception.ResourceNotFoundException;
import tn.souktn.notification.exception.ServiceUnavailableException;

@Service
@RequiredArgsConstructor
public class UserProfileLookupService {
    private final UserProfileClient userProfileClient;

    public UserProfileResponse findById(String userId, String authorization) {
        try {
            return userProfileClient.findById(userId, authorization);
        } catch (FeignException.NotFound exception) {
            throw new ResourceNotFoundException("User profile not found: " + userId);
        } catch (DecodeException exception) {
            throw new BadGatewayException("User service returned an unreadable response", exception);
        } catch (RetryableException exception) {
            throw new ServiceUnavailableException("User service is unavailable", exception);
        } catch (FeignException exception) {
            if (exception.status() >= 400 && exception.status() < 500) {
                throw exception;
            }
            throw new ServiceUnavailableException("User service is unavailable", exception);
        }
    }
}
