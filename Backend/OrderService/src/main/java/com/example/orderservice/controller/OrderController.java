package com.example.orderservice.controller;

import com.example.orderservice.api.dto.ChangeOrderStatusRequest;
import com.example.orderservice.api.dto.CreateOrderRequest;
import com.example.orderservice.api.dto.OrderResponse;
import com.example.orderservice.api.dto.UpdateOrderRequest;
import com.example.orderservice.service.OrderService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.http.ResponseEntity;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    public ResponseEntity<OrderResponse> create(
            @Valid @RequestBody CreateOrderRequest request, Authentication authentication) {
        requireClientOrAdmin(authentication);
        if (!isAdmin(authentication)) {
            request = new CreateOrderRequest(request.orderNumber(), authentication.getName(),
                    request.shippingAddress(), request.items());
        }
        OrderResponse order = orders.create(request);
        return ResponseEntity.created(URI.create("/api/orders/" + order.id())).body(order);
    }

    @GetMapping
    public List<OrderResponse> findAll() {
        return orders.findAll();
    }

    @GetMapping("/{id}")
    public OrderResponse findById(@PathVariable Long id, Authentication authentication) {
        OrderResponse order = orders.findById(id);
        requireOrderAccess(order, authentication);
        return order;
    }

    @PutMapping("/{id}")
    public OrderResponse update(
            @PathVariable Long id, @Valid @RequestBody UpdateOrderRequest request) {
        return orders.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        orders.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PatchMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id, Authentication authentication) {
        requireClientOrAdmin(authentication);
        return orders.cancel(id, authentication.getName(), isAdmin(authentication));
    }

    @PatchMapping("/{id}/status")
    public OrderResponse changeStatus(
            @PathVariable Long id,
            @Valid @RequestBody ChangeOrderStatusRequest request) {
        return orders.changeStatus(id, request.status());
    }

    private static void requireOrderAccess(OrderResponse order, Authentication authentication) {
        if (isAdmin(authentication)) return;
        if (hasRole(authentication, "CLIENT") && order.userId().equals(authentication.getName())) return;
        if (hasRole(authentication, "VENDOR")) {
            Object shopClaim = authentication.getPrincipal() instanceof org.springframework.security.oauth2.jwt.Jwt jwt
                    ? jwt.getClaims().get("shop_id") : null;
            if (shopClaim != null && order.items().stream().allMatch(item ->
                    shopClaim.toString().equals(String.valueOf(item.shopId())))) return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès à cette commande refusé");
    }

    private static void requireClientOrAdmin(Authentication authentication) {
        if (!isAdmin(authentication) && !hasRole(authentication, "CLIENT")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Rôle client requis");
        }
    }

    private static boolean isAdmin(Authentication authentication) {
        return hasRole(authentication, "ADMIN");
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).anyMatch(authority -> authority.equals("ROLE_" + role));
    }

}
