package tn.souktn.delivery.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;

/** ddl-auto=update n'élargit pas un ENUM MySQL : les colonnes deviennent VARCHAR pour FAILED et RETURNED. */
@Component
public class DeliverySchemaFix implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DeliverySchemaFix.class);

    private final DataSource dataSource;

    public DeliverySchemaFix(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE deliveries MODIFY COLUMN status VARCHAR(20) NOT NULL");
            statement.execute("ALTER TABLE delivery_tracking_events MODIFY COLUMN status VARCHAR(20) NOT NULL");
        } catch (Exception ex) {
            log.warn("Colonnes status non modifiées : {}", ex.getMessage());
        }
    }
}
