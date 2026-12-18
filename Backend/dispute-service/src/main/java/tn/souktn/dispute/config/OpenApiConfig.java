package tn.souktn.dispute.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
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
        // Les groupes affichés dans Swagger UI, dans cet ordre
        List<Tag> tags = List.of(
                new Tag().name("Dispute Management").description("Création, consultation, modification et suppression des litiges"),
                new Tag().name("Dispute Actions").description("Réponse du vendeur, résolution, évaluation, rappels et escalade"),
                new Tag().name("Dispute Insights").description("Dossier complet, notifications, statistiques et historique"));
        return new OpenAPI().servers(List.of(new Server().url("/"))).tags(tags)
                .components(new Components().addSecuritySchemes("bearerAuth", new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth")).info(new Info()
                .title("SoukTn - Dispute Service API")
                .description("Microservice de gestion des litiges et du support client")
                .version("1.0.0"));
    }
}
