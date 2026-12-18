package org.example.productservice.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitMQConfig.class);

    @Bean
    public Queue productQueue() {
        return new Queue("productQueue", true);
    }

    @RabbitListener(queues = "productQueue")
    public void listen(String message) {
        log.info("Received from productQueue: {}", message);
    }
}
