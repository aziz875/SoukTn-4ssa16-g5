package tn.souktn.notification;

import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
public class TestRabbitConfiguration {

    @Bean
    ConnectionFactory testRabbitConnectionFactory() {
        return new CachingConnectionFactory("localhost");
    }

}
