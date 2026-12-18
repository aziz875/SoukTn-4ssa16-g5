package tn.souktn.notification.config;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
public class RabbitConfiguration {
    public static final String MARKETPLACE_EXCHANGE = "marketplace.events";
    public static final String DELIVERY_EXCHANGE = "delivery.exchange";
    public static final String DISPUTE_EXCHANGE = "dispute.exchange";
    public static final String USER_REGISTERED_QUEUE = "user.registered.queue";
    public static final String MARKETPLACE_QUEUE = "notification.marketplace.events";
    public static final String DELIVERY_QUEUE = "notification.delivery.events";
    public static final String DISPUTE_QUEUE = "notification.dispute.events";

    @Bean
    Declarables notificationTopology(
            @Value("${notification.queue.name:notification.events}") String genericQueueName) {
        TopicExchange marketplace = new TopicExchange(MARKETPLACE_EXCHANGE, true, false);
        TopicExchange delivery = new TopicExchange(DELIVERY_EXCHANGE, true, false);
        TopicExchange dispute = new TopicExchange(DISPUTE_EXCHANGE, true, false);

        Queue generic = new Queue(genericQueueName, true);
        // User Service declares this same durable queue and binding when it publishes USER_REGISTERED.
        Queue userRegistered = new Queue(USER_REGISTERED_QUEUE, true);
        Queue marketplaceEvents = withDeadLetterQueue(MARKETPLACE_QUEUE);
        Queue deliveryEvents = withDeadLetterQueue(DELIVERY_QUEUE);
        Queue disputeEvents = withDeadLetterQueue(DISPUTE_QUEUE);

        return new Declarables(
                marketplace, delivery, dispute,
                generic, userRegistered, marketplaceEvents, deliveryEvents, disputeEvents,
                new Queue(MARKETPLACE_QUEUE + ".dlq", true),
                new Queue(DELIVERY_QUEUE + ".dlq", true),
                new Queue(DISPUTE_QUEUE + ".dlq", true),
                BindingBuilder.bind(userRegistered).to(marketplace).with("user.registered"),
                BindingBuilder.bind(marketplaceEvents).to(marketplace).with("order.created"),
                BindingBuilder.bind(marketplaceEvents).to(marketplace).with("order.cancelled"),
                BindingBuilder.bind(marketplaceEvents).to(marketplace).with("payment.completed"),
                BindingBuilder.bind(marketplaceEvents).to(marketplace).with("payment.failed"),
                BindingBuilder.bind(deliveryEvents).to(delivery).with("delivery.status.changed"),
                BindingBuilder.bind(disputeEvents).to(dispute).with("dispute.#"),
                BindingBuilder.bind(disputeEvents).to(dispute).with("refund.#"));
    }

    /**
     * Convertisseur JSON pour NotificationListener (message -> NotificationEvent).
     * Spring Boot l'applique tout seul au rabbitListenerContainerFactory qu'il construit : on ne déclare PAS
     * de factory à la main, sinon les réglages spring.rabbitmq.listener.* (retry, requeue-rejected,
     * auto-startup=false des tests) seraient ignorés.
     */
    @Bean
    JacksonJsonMessageConverter messageConverter() {
        return new JacksonJsonMessageConverter();
    }

    @Bean
    @ConditionalOnMissingBean(ConnectionFactory.class)
    CachingConnectionFactory rabbitConnectionFactory(
            @Value("${spring.rabbitmq.host:localhost}") String host,
            @Value("${spring.rabbitmq.port:5672}") int port,
            @Value("${spring.rabbitmq.username:guest}") String username,
            @Value("${spring.rabbitmq.password:guest}") String password,
            @Value("${spring.rabbitmq.virtual-host:/}") String virtualHost) {
        CachingConnectionFactory factory = new CachingConnectionFactory(host, port);
        factory.setUsername(username);
        factory.setPassword(password);
        factory.setVirtualHost(virtualHost);
        return factory;
    }

    @Bean(name = "rabbitListenerContainerFactory")
    SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            JacksonJsonMessageConverter messageConverter,
            @Value("${spring.rabbitmq.listener.simple.auto-startup:true}") boolean autoStartup) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter);
        factory.setAutoStartup(autoStartup);
        return factory;
    }

    @Bean
    @Profile("!test")
    @ConditionalOnMissingBean(RabbitAdmin.class)
    RabbitAdmin rabbitAdmin(ConnectionFactory connectionFactory) {
        return new RabbitAdmin(connectionFactory);
    }

    private static Queue withDeadLetterQueue(String name) {
        return QueueBuilder.durable(name)
                .deadLetterExchange("")
                .deadLetterRoutingKey(name + ".dlq")
                .build();
    }
}
