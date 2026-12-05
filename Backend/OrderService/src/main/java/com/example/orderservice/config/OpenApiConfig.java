package com.example.orderservice.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger UI : http://localhost:8083/swagger-ui.html
 * Définition JSON : http://localhost:8083/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI orderOpenAPI() {
        // Serveur "/" = adresse de la page : "Try it out" marche en direct (8083) ET via la Gateway (8080)
        return new OpenAPI().servers(List.of(new Server().url("/"))).info(new Info()
                .title("SoukTn - Order Service API")
                .description("Microservice de gestion du panier et des commandes")
                .version("1.0.0"));
    }
}
