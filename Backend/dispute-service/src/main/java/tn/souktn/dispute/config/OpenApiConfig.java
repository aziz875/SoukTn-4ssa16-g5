package tn.souktn.dispute.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Métadonnées affichées en haut de Swagger UI.
 * Swagger UI : http://localhost:8086/swagger-ui.html
 * Définition JSON : http://localhost:8086/v3/api-docs
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI disputeOpenAPI() {
        // Serveur "/" = adresse de la page : "Try it out" marche en direct (8086) ET via la Gateway (8080)
        return new OpenAPI().servers(List.of(new Server().url("/"))).info(new Info()
                .title("SoukTn - Dispute Service API")
                .description("Microservice de gestion des litiges et du support client")
                .version("1.0.0"));
    }
}
