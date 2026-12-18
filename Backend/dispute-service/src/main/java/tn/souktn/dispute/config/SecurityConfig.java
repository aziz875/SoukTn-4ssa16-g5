package tn.souktn.dispute.config;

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
                        .requestMatchers(HttpMethod.POST, "/api/disputes/*/vendor-response").hasRole("VENDOR")
                        .requestMatchers(HttpMethod.POST, "/api/disputes/*/resolve",
                                "/api/disputes/*/auto-assess", "/api/disputes/escalate-overdue",
                                "/api/disputes/remind-overdue").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/disputes/vendor/**").hasAnyRole("VENDOR", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/disputes/customer/**").hasAnyRole("CLIENT", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/disputes").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/disputes").hasRole("CLIENT")
                        .requestMatchers(HttpMethod.PUT, "/api/disputes/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/disputes/**").hasRole("ADMIN")
                        .requestMatchers("/api/disputes/**").hasAnyRole("CLIENT", "VENDOR", "ADMIN")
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
