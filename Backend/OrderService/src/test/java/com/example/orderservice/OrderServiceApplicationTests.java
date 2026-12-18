package com.example.orderservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.orderservice.api.dto.CartItemRequest;
import com.example.orderservice.api.dto.CartResponse;
import com.example.orderservice.api.dto.CreateCartItemRequest;
import com.example.orderservice.api.dto.CreateCartRequest;
import com.example.orderservice.api.dto.CreateOrderItemRequest;
import com.example.orderservice.api.dto.CreateOrderRequest;
import com.example.orderservice.api.dto.OrderItemResponse;
import com.example.orderservice.api.dto.OrderItemRequest;
import com.example.orderservice.api.dto.OrderResponse;
import com.example.orderservice.api.dto.UpdateCartItemRequest;
import com.example.orderservice.api.dto.UpdateCartRequest;
import com.example.orderservice.client.CatalogClient;
import com.example.orderservice.client.CatalogProductResponse;
import com.example.orderservice.client.UserClient;
import com.example.orderservice.entity.OrderStatus;
import com.example.orderservice.health.OrderServiceHealthIndicator;
import com.example.orderservice.messaging.OrderRabbitConfig;
import com.example.orderservice.service.CartItemService;
import com.example.orderservice.service.CartService;
import com.example.orderservice.service.OrderItemService;
import com.example.orderservice.service.OrderService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.endpoint.web.WebEndpointsSupplier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties = "spring.cloud.config.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderServiceApplicationTests {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtAuthenticationConverter jwtAuthenticationConverter;

    @Autowired
    private CartService carts;

    @Autowired
    private CartItemService cartItems;

    @Autowired
    private OrderService orders;

    @Autowired
    private OrderItemService orderItems;

    @Autowired
    private OrderServiceHealthIndicator healthIndicator;

    @Autowired
    private WebEndpointsSupplier webEndpointsSupplier;

    @MockitoBean
    private UserClient users;

    @MockitoBean
    private CatalogClient catalog;

    @MockitoBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void contextLoads() {
    }

    @Test
    void actuatorExposesHealthInfoMetricsAndLoggers() {
        Set<String> endpointIds = webEndpointsSupplier.getEndpoints().stream()
                .map(endpoint -> endpoint.getEndpointId().toString())
                .collect(Collectors.toSet());

        assertTrue(endpointIds.containsAll(Set.of("health", "info", "metrics", "loggers")));
        assertEquals("UP", healthIndicator.health().getStatus().getCode());
    }

    @Test
    void apiEndpointsRequireAuthenticationAndTheRightRole() throws Exception {
        // Public : health et documentation de l'API
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk());

        // Sans jeton : 401
        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isUnauthorized());

        // GET /api/orders (toutes les commandes) est reserve a ADMIN
        mockMvc.perform(get("/api/orders")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_user"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/orders")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/orders")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
    }

    @Test
    void orderEndpointsApplyRoleAuthorization() throws Exception {
        String request = "{\"status\":\"CONFIRMED\"}";

        // DELETE /api/orders/** : ADMIN uniquement (403 pour les autres, 404 si la commande n'existe pas)
        mockMvc.perform(delete("/api/orders/999")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/orders/999")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_user"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/orders/999")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());

        // PATCH /api/orders/{id}/status : ADMIN ou DELIVERY
        mockMvc.perform(patch("/api/orders/999/status")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_user")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/orders/999/status")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CLIENT")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/orders/999/status")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isNotFound());
    }

    @Test
    void convertsKeycloakRealmAndOrderServiceClientRolesToAuthorities() {
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .subject("test-user")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .claim("realm_access", Map.of("roles", List.of("user")))
                .claim("resource_access", Map.of("order-service", Map.of("roles", List.of("admin"))))
                .build();

        AbstractAuthenticationToken authentication = jwtAuthenticationConverter.convert(jwt);
        Set<String> authorities = authentication.getAuthorities().stream()
                .map(authority -> authority.getAuthority())
                .collect(Collectors.toSet());

        assertTrue(authorities.containsAll(Set.of("ROLE_user", "ROLE_admin")));
    }

    @Test
    void cartCrudPersistsAndUpdatesItems() {
        CartResponse created = carts.create(new CreateCartRequest("user-cart-test"));
        carts.addItem(created.id(), new CartItemRequest(12L, 2));

        CartResponse updated = carts.update(
                created.id(),
                new UpdateCartRequest("user-cart-test", List.of(new CartItemRequest(13L, 1))));

        assertEquals(13L, updated.items().getFirst().productId());
        assertEquals(1, updated.items().getFirst().quantity());

        carts.delete(created.id());
        assertThrows(ResponseStatusException.class, () -> carts.findById(created.id()));
    }

    @Test
    void cartItemCrudKeepsParentCartUpdated() {
        CartResponse cart = carts.create(new CreateCartRequest("user-cart-item-test"));
        var created = cartItems.create(new CreateCartItemRequest(cart.id(), 31L, 2));

        var updated = cartItems.update(created.id(), new UpdateCartItemRequest(32L, 5));

        assertEquals(32L, updated.productId());
        assertEquals(5, carts.findById(cart.id()).items().getFirst().quantity());

        cartItems.delete(created.id());
        assertThrows(ResponseStatusException.class, () -> cartItems.findById(created.id()));
    }

    @Test
    void orderCrudPersistsItemsAndCalculatedTotal() {
        when(catalog.getById(22L))
                .thenReturn(new CatalogProductResponse(22L, 3L, "Test product", new BigDecimal("2.50")));
        OrderResponse created = orders.create(new CreateOrderRequest(
                "ORD-TEST-1",
                "user-order-test",
                "Tunis",
                List.of(new OrderItemRequest(22L, 3))));

        assertEquals(new BigDecimal("7.50"), created.totalAmount());
        assertEquals(OrderStatus.PENDING, created.status());
        assertEquals("Test product", created.items().getFirst().productName());
        assertEquals(3L, created.items().getFirst().shopId());
        assertEquals(new BigDecimal("2.50"), created.items().getFirst().unitPrice());
        verify(users).findById("user-order-test");
        verify(catalog).getById(22L);

        OrderResponse confirmed = orders.changeStatus(created.id(), OrderStatus.CONFIRMED);
        assertEquals(OrderStatus.CONFIRMED, confirmed.status());
        assertEquals(new BigDecimal("7.50"), orders.findById(created.id()).totalAmount());
    }

    @Test
    void creatingOrderPublishesJsonEventToRabbitAfterCommit() {
        when(catalog.getById(23L))
                .thenReturn(new CatalogProductResponse(23L, 3L, "Async product", new BigDecimal("4.00")));

        OrderResponse created = orders.create(new CreateOrderRequest(
                "ORD-EVENT-" + System.nanoTime(),
                "user-order-event-test",
                "Tunis",
                List.of(new OrderItemRequest(23L, 2))));

        verify(rabbitTemplate).convertAndSend(
                eq(OrderRabbitConfig.ORDER_EXCHANGE),
                eq(OrderRabbitConfig.ORDER_CREATED_ROUTING_KEY),
                argThat((String message) ->
                        message.contains("\"event\":\"ORDER_CREATED\"")
                                && message.contains("\"orderId\":" + created.id())
                                && message.contains("\"userId\":\"user-order-event-test\"")
                                && message.contains("\"totalAmount\":8.00")
                                && message.contains("\"eventId\":\"")));
    }

    @Test
    void orderItemCrudRecalculatesTotalAndRejectsChangesAfterConfirmation() {
        when(catalog.getById(41L))
                .thenReturn(new CatalogProductResponse(41L, 4L, "Original product", new BigDecimal("2.00")));
        when(catalog.getById(42L))
                .thenReturn(new CatalogProductResponse(42L, 4L, "Additional product", new BigDecimal("3.00")))
                .thenReturn(new CatalogProductResponse(42L, 4L, "Updated product", new BigDecimal("4.00")));
        OrderResponse order = orders.create(new CreateOrderRequest(
                "ORD-ITEM-TEST-" + System.nanoTime(),
                "user-order-item-test",
                "Tunis",
                List.of(new OrderItemRequest(41L, 2))));
        OrderItemResponse item = orderItems.create(new CreateOrderItemRequest(
                order.id(), 42L, 1));

        assertEquals(new BigDecimal("7.00"), orders.findById(order.id()).totalAmount());

        orderItems.update(
                item.id(),
                new OrderItemRequest(42L, 2));
        assertEquals(new BigDecimal("12.00"), orders.findById(order.id()).totalAmount());

        orderItems.delete(item.id());
        assertEquals(new BigDecimal("4.00"), orders.findById(order.id()).totalAmount());

        orders.changeStatus(order.id(), OrderStatus.CONFIRMED);
        assertThrows(ResponseStatusException.class, () -> orderItems.delete(order.items().getFirst().id()));
    }
}
