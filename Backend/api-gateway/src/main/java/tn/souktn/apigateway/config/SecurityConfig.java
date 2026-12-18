package tn.souktn.apigateway.config;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.authentication.ReactiveJwtAuthenticationConverterAdapter;
import org.springframework.security.web.server.SecurityWebFilterChain;

@Configuration
@EnableWebFluxSecurity
public class SecurityConfig {

    @Bean
    SecurityWebFilterChain securityWebFilterChain(ServerHttpSecurity http) {
        return http.csrf(ServerHttpSecurity.CsrfSpec::disable)
                .authorizeExchange(exchanges -> exchanges
                        .pathMatchers("/actuator/health", "/actuator/info", "/swagger-ui.html",
                                "/swagger-ui/**", "/webjars/**", "/v3/api-docs/**",
                                "/api/*/v3/api-docs/**", "/api/users/v3/api-docs/**",
                                "/api/catalog/v3/api-docs/**").permitAll()
                        .pathMatchers(HttpMethod.POST,
                                "/api/users/signup", "/api/users/login", "/api/users/signin").permitAll()
                        // Public use cases: browse/search catalog and consult product reviews.
                        .pathMatchers(HttpMethod.GET, "/api/products/test-deliveries").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/products", "/api/products/**",
                                "/api/categories", "/api/categories/**", "/api/images", "/api/images/**",
                                "/api/reviews", "/api/reviews/**").permitAll()
                        .pathMatchers(HttpMethod.POST, "/api/reviews/**").hasRole("CLIENT")
                        .pathMatchers(HttpMethod.PUT, "/api/reviews/**").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers(HttpMethod.DELETE, "/api/reviews/**").hasAnyRole("CLIENT", "ADMIN")
                        // User Service applies owner/admin checks to individual profiles.
                        .pathMatchers(HttpMethod.GET, "/api/users").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/users").hasRole("ADMIN")
                        .pathMatchers("/api/users/**").hasAnyRole("CLIENT", "VENDOR", "ADMIN")
                        .pathMatchers("/api/products/**", "/api/images/**").hasAnyRole("VENDOR", "ADMIN")
                        .pathMatchers("/api/categories/**").hasRole("ADMIN")
                        // Customer cart/orders, vendor order views, and staff-managed transitions.
                        .pathMatchers("/api/orders/vendor/**").hasAnyRole("VENDOR", "ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/orders/me").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/orders").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/orders").hasRole("CLIENT")
                        .pathMatchers(HttpMethod.PATCH, "/api/orders/*/cancel").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/orders/*/status").hasAnyRole("ADMIN", "DELIVERY")
                        .pathMatchers(HttpMethod.GET, "/api/carts").hasRole("ADMIN")
                        .pathMatchers("/api/carts/**", "/api/cart-items/**").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers("/api/orders/**", "/api/order-items/**", "/api/cart/**")
                                .hasAnyRole("CLIENT", "VENDOR", "ADMIN")
                        // Refund/hold administration and manual payment status changes are restricted.
                        .pathMatchers("/api/payments/holds/**", "/api/refunds/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/payments/*/status").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.DELETE, "/api/payments/**", "/api/invoices/**",
                                "/api/invoice-lines/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/invoices").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/invoices/number/**").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/invoices/status/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/invoices/*").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers(HttpMethod.POST, "/api/invoices/**", "/api/invoice-lines/**")
                                .hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PUT, "/api/invoices/**", "/api/invoice-lines/**")
                                .hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/invoices/**", "/api/invoice-lines/**")
                                .hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/invoice-lines").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/invoice-lines/product/**", "/api/invoice-lines/shop/**",
                                "/api/invoice-lines/*").hasAnyRole("VENDOR", "ADMIN")
                        .pathMatchers("/api/payments/**").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers("/api/invoices/**", "/api/invoice-lines/**").hasRole("ADMIN")
                        // Clients track deliveries, delivery agents update progress, admins assign them.
                        .pathMatchers(HttpMethod.PATCH, "/api/deliveries/*/assign/**").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.PATCH, "/api/deliveries/*/status").hasAnyRole("DELIVERY", "ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/deliveries/order/**")
                                .hasAnyRole("CLIENT", "DELIVERY", "ADMIN")
                        .pathMatchers("/api/drivers/**").hasAnyRole("DELIVERY", "ADMIN")
                        .pathMatchers("/api/deliveries/**").hasAnyRole("CLIENT", "DELIVERY", "ADMIN")
                        // Client disputes, vendor replies, and administrator decisions.
                        .pathMatchers(HttpMethod.POST, "/api/disputes/*/vendor-response").hasRole("VENDOR")
                        .pathMatchers(HttpMethod.POST, "/api/disputes/*/resolve", "/api/disputes/*/auto-assess",
                                "/api/disputes/escalate-overdue", "/api/disputes/remind-overdue").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/disputes/vendor/**").hasAnyRole("VENDOR", "ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/disputes/customer/**").hasAnyRole("CLIENT", "ADMIN")
                        .pathMatchers(HttpMethod.GET, "/api/disputes").hasRole("ADMIN")
                        .pathMatchers("/api/disputes/**").hasAnyRole("CLIENT", "VENDOR", "ADMIN")
                        // Notifications belong to signed-in users; direct administration is restricted.
                        .pathMatchers(HttpMethod.POST, "/api/notifications").hasRole("ADMIN")
                        .pathMatchers(HttpMethod.DELETE, "/api/notifications/**").hasRole("ADMIN")
                        .pathMatchers("/api/notifications/**").hasAnyRole("CLIENT", "ADMIN")
                        .anyExchange().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(
                        new ReactiveJwtAuthenticationConverterAdapter(keycloakJwtAuthenticationConverter()))))
                .build();
    }

    private static JwtAuthenticationConverter keycloakJwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter scopes = new JwtGrantedAuthoritiesConverter();
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> {
            Collection<GrantedAuthority> authorities = new LinkedHashSet<>();
            Collection<GrantedAuthority> scopeAuthorities = scopes.convert(jwt);
            if (scopeAuthorities != null) authorities.addAll(scopeAuthorities);
            addRoles(jwt.getClaims().get("realm_access"), authorities);
            Object resourceAccess = jwt.getClaims().get("resource_access");
            if (resourceAccess instanceof Map<?, ?> clients) {
                clients.values().forEach(client -> addRoles(client, authorities));
            }
            return authorities;
        });
        return converter;
    }

    private static void addRoles(Object access, Collection<GrantedAuthority> authorities) {
        if (access instanceof Map<?, ?> claims && claims.get("roles") instanceof Collection<?> roles) {
            roles.stream().filter(String.class::isInstance).map(String.class::cast)
                    .map(role -> (GrantedAuthority) () -> "ROLE_" + role)
                    .forEach(authorities::add);
        }
    }
}
