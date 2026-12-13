package com.example.orderservice.config;

import java.sql.Connection;
import java.sql.Statement;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** ddl-auto=update n'élargit pas un ENUM MySQL : la colonne devient VARCHAR pour accepter RETURNED. */
@Component
public class OrderSchemaFix implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OrderSchemaFix.class);

    private final DataSource dataSource;

    public OrderSchemaFix(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("ALTER TABLE orders MODIFY COLUMN status VARCHAR(20)");
        } catch (Exception ex) {
            log.warn("Colonne orders.status non modifiée : {}", ex.getMessage());
        }
    }
}
