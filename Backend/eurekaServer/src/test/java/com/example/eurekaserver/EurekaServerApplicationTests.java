package tn.souktn.apigateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.cloud.config.enabled=false",
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false"
        }
)
@AutoConfigureWebTestClient
class ApiGatewayApplicationTests {

    @Autowired
    private WebTestClient webTestClient;

    @MockitoBean
    private ReactiveJwtDecoder jwtDecoder;

    @org.junit.jupiter.api.BeforeEach
    void configureTestJwtDecoder() {
        when(jwtDecoder.decode(anyString())).thenAnswer(invocation -> {
            String token = invocation.getArgument(0);
            String role = token.substring(0, token.indexOf('-')).toUpperCase();
            return Mono.just(Jwt.withTokenValue(token)
                    .header("alg", "none")
                    .subject("test-user")
                    .claim("realm_access", java.util.Map.of("roles", java.util.List.of(role)))
                    .build());
        });
    }

    @Test
    void contextLoads() {
    }

    @Test
    void protectedApiRoutesRequireAuthentication() {
        webTestClient.get()
                .uri("/api/orders")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void actuatorInfoRemainsPublic() {
        webTestClient.get()
                .uri("/actuator/info")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void swaggerUiAndDocsRemainPublic() {
        webTestClient.get()
                .uri("/swagger-ui/index.html")
                .exchange()
                .expectStatus().isOk();

        webTestClient.get()
                .uri("/v3/api-docs/swagger-config")
                .exchange()
                .expectStatus().isOk();
    }

    @Test
    void signupAndCatalogArePublicButUserListIsProtected() {
        for (String path : new String[]{"/api/users/signup", "/api/users/login", "/api/users/signin"}) {
            webTestClient.post()
                    .uri(path)
                    .exchange()
                    .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        for (String path : new String[]{"/api/products", "/api/categories", "/api/images"}) {
            webTestClient.get()
                    .uri(path)
                    .exchange()
                    .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        }

        webTestClient.get()
                .uri("/api/users")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void paymentAndRefundAdministrationRequiresAdminRole() {
        webTestClient.patch()
                .uri("/api/payments/1/status?status=COMPLETED")
                .header("Authorization", "Bearer client-token")
                .exchange()
                .expectStatus().isForbidden();

        webTestClient.post()
                .uri("/api/refunds")
                .header("Authorization", "Bearer client-token")
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void roleAuthorizationMatchesTheServiceUseCases() {
        // A valid role reaches an enabled route; the unavailable downstream then returns 503.
        webTestClient.post()
                .uri("/api/products")
                .header("Authorization", "Bearer client-token")
                .exchange()
                .expectStatus().isForbidden();

        webTestClient.patch()
                .uri("/api/deliveries/1/assign/2")
                .header("Authorization", "Bearer client-token")
                .exchange()
                .expectStatus().isForbidden();

        webTestClient.post()
                .uri("/api/orders")
                .header("Authorization", "Bearer client-token")
                .exchange()
                .expectStatus().value(status -> assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), status));

        webTestClient.post()
                .uri("/api/products")
                .header("Authorization", "Bearer vendor-token")
                .exchange()
                .expectStatus().value(status -> assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), status));

        webTestClient.post()
                .uri("/api/categories")
                .header("Authorization", "Bearer vendor-token")
                .exchange()
                .expectStatus().isForbidden();

        webTestClient.patch()
                .uri("/api/deliveries/1/status")
                .header("Authorization", "Bearer delivery-token")
                .exchange()
                .expectStatus().value(status -> assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), status));

        webTestClient.post()
                .uri("/api/orders")
                .header("Authorization", "Bearer delivery-token")
                .exchange()
                .expectStatus().isForbidden();

        webTestClient.get()
                .uri("/api/users")
                .header("Authorization", "Bearer admin-token")
                .exchange()
                .expectStatus().value(status -> assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), status));

        webTestClient.post()
                .uri("/api/categories")
                .header("Authorization", "Bearer admin-token")
                .exchange()
                .expectStatus().value(status -> assertEquals(HttpStatus.SERVICE_UNAVAILABLE.value(), status));
    }

}
