package tn.souktn.delivery.config;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        return http.csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health", "/actuator/info", "/v3/api-docs/**",
                                "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/deliveries/order/**",
                                "/api/deliveries/tracking/**").hasAnyRole("CLIENT", "DELIVERY", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/deliveries/driver/**")
                                .hasAnyRole("DELIVERY", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/deliveries").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/deliveries/*/status")
                                .hasAnyRole("DELIVERY", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/deliveries/*/assign/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/deliveries/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/deliveries/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/deliveries/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/drivers").hasRole("ADMIN")
                        .requestMatchers("/api/drivers/**").hasAnyRole("DELIVERY", "ADMIN")
                        .requestMatchers("/api/deliveries/**").hasAnyRole("CLIENT", "DELIVERY", "ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(jwtAuthenticationConverter)))
                .build();
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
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
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .forEach(authorities::add);
        }
    }
}
