package tn.souktn.delivery.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.List;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI deliveryOpenAPI() {
        return new OpenAPI()
                .servers(List.of(new Server().url("/")))
                .info(new Info()
                        .title("SoukTn - Delivery & Logistics Service (Jdidi Aziz)")
                        .version("1.0.0")
                        .description("Microservice de gestion des livraisons et livreurs — SoukTn (4SSA16 - Groupe 5)")
                        .contact(new Contact().name("Jdidi Aziz")));
    }
}
