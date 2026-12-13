package tn.souktn.dispute.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/**
 * Hibernate crée la colonne status comme un ENUM MySQL. Avec ddl-auto=update, il ne l'élargit pas
 * quand on ajoute une valeur (ici ESCALATED) : l'enregistrement échouerait ("Data truncated").
 * On la convertit donc une fois en VARCHAR. L'opération est sans danger si elle est déjà faite.
 */
@Component
public class DisputeSchemaFix implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DisputeSchemaFix.class);

    private final DataSource dataSource;

    public DisputeSchemaFix(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE disputes MODIFY COLUMN status VARCHAR(20) NOT NULL");
        } catch (Exception ex) {
            log.warn("Colonne disputes.status non modifiée : {}", ex.getMessage());
        }
    }
}
