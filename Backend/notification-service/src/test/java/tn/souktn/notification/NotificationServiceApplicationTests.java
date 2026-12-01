package tn.souktn.notification;

import feign.FeignException;
import feign.RetryableException;
import feign.codec.DecodeException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import tn.souktn.notification.client.UserProfileClient;
import tn.souktn.notification.dto.UserProfileResponse;
import tn.souktn.notification.repository.NotificationRepository;
import tn.souktn.notification.user.repository.UserProfileRepository;

import java.time.LocalDateTime;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationServiceApplicationTests {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserProfileRepository userProfileRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @MockitoBean
    private UserProfileClient userProfileClient;

    @Test
    void contextLoads() {
    }

    @Test
    void exposesSwaggerApiDocumentation() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("SoukTn Notification Service API"))
                .andExpect(jsonPath("$.paths['/api/notifications']").exists())
                .andExpect(jsonPath("$.paths['/api/notifications/recipients/{userId}']").exists())
                .andExpect(jsonPath("$.paths['/api/reviews']").exists())
                .andExpect(jsonPath("$.paths['/api/users']").exists());
    }

    @Test
    void looksUpRecipientThroughUserServiceAndForwardsAuthorization() throws Exception {
        String authorization = "Bearer test-token";
        when(userProfileClient.findById("user-1", authorization))
                .thenReturn(new UserProfileResponse(
                        "user-1",
                        "Ahmed",
                        "Test",
                        "ahmed@example.com",
                        "+21612345678",
                        LocalDateTime.parse("2026-11-30T10:00:00"),
                        LocalDateTime.parse("2026-11-30T10:00:00")));

        mockMvc.perform(get("/api/notifications/recipients/user-1")
                        .header(HttpHeaders.AUTHORIZATION, authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("user-1"))
                .andExpect(jsonPath("$.first_name").value("Ahmed"))
                .andExpect(jsonPath("$.last_name").value("Test"));

        verify(userProfileClient).findById("user-1", authorization);
    }

    @Test
    void mapsMissingRemoteProfileToNotFound() throws Exception {
        when(userProfileClient.findById("missing-user", null))
                .thenThrow(mock(FeignException.NotFound.class));

        mockMvc.perform(get("/api/notifications/recipients/missing-user"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("User profile not found: missing-user"));
    }

    @Test
    void mapsUnavailableUserServiceToServiceUnavailable() throws Exception {
        when(userProfileClient.findById("user-1", null))
                .thenThrow(mock(RetryableException.class));

        mockMvc.perform(get("/api/notifications/recipients/user-1"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void mapsUnreadableUserServiceResponseToBadGateway() throws Exception {
        when(userProfileClient.findById("user-1", null))
                .thenThrow(mock(DecodeException.class));

        mockMvc.perform(get("/api/notifications/recipients/user-1"))
                .andExpect(status().isBadGateway());
    }

    @Test
    void preservesRemoteAuthenticationFailures() throws Exception {
        FeignException.Unauthorized unauthorized = mock(FeignException.Unauthorized.class);
        when(unauthorized.status()).thenReturn(401);
        when(userProfileClient.findById("user-1", "Bearer invalid"))
                .thenThrow(unauthorized);

        mockMvc.perform(get("/api/notifications/recipients/user-1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createsNotificationFromSwaggerExampleWithoutAcceptingGeneratedFields() throws Exception {
        notificationRepository.deleteAll();
        mockMvc.perform(post("/api/notifications")
                        .contentType("application/json")
                        .content("""
                                {
                                  "id": 0,
                                  "recipientId": "test-recipient",
                                  "title": "Test notification",
                                  "message": "Test message",
                                  "actionUrl": "/orders/1",
                                  "channel": "IN_APP",
                                  "status": "UNREAD",
                                  "createdAt": "2026-11-27T12:23:15.111Z",
                                  "readAt": "2026-11-27T12:23:15.111Z"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.id").value(not(0)))
                .andExpect(jsonPath("$.status").value("UNREAD"))
                .andExpect(jsonPath("$.readAt").value(nullValue()));
    }

    @Test
    void managesUserProfilesThroughCrudEndpoints() throws Exception {
        userProfileRepository.deleteAll();
        String createRequest = """
                {
                  "id": "keycloak-user-1",
                  "firstName": "Ahmed",
                  "lastName": "Test",
                  "email": "ahmed@example.com",
                  "phone": "+21612345678"
                }
                """;

        mockMvc.perform(post("/api/users")
                        .contentType("application/json")
                        .content(createRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("keycloak-user-1"));

        mockMvc.perform(get("/api/users/keycloak-user-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ahmed@example.com"));

        mockMvc.perform(put("/api/users/keycloak-user-1")
                        .contentType("application/json")
                        .content("""
                                {
                                  "firstName": "Ahmed",
                                  "lastName": "Updated",
                                  "email": "ahmed@example.com",
                                  "phone": "+21698765432"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastName").value("Updated"));

        mockMvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("keycloak-user-1"));

        mockMvc.perform(delete("/api/users/keycloak-user-1"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/keycloak-user-1"))
                .andExpect(status().isNotFound());
    }
}
