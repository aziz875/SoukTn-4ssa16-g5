package tn.souktn.dispute.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Dispute publie ses événements sur l'exchange "dispute.exchange" (type topic).
 * Chaque service intéressé crée sa propre queue liée à cet exchange :
 *  - payment  : payment.dispute.queue (gel / dégel, A1) et payment.refund.queue (saga de remboursement)
 *  - dispute  : dispute.notification.queue (notifications), dispute.admin.queue (escalades),
 *               dispute.refund.queue (réponses de payment), dispute.vendor.queue (vendeur bloqué)
 *  - order    : order.dispute.queue (retour de commande)
 *  - delivery : delivery.dispute.queue (enlèvement du retour)
 */
@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE = "dispute.exchange";
    public static final String NOTIFICATION_QUEUE = "dispute.notification.queue";
    public static final String ADMIN_QUEUE = "dispute.admin.queue";
    public static final String REFUND_REPLY_QUEUE = "dispute.refund.queue";
    public static final String ROUTING_PATTERN = "dispute.#";

    public static final String KEY_OPENED = "dispute.opened";
    public static final String KEY_STATUS_CHANGED = "dispute.status.changed";
    public static final String KEY_REMINDER = "dispute.reminder";
    public static final String KEY_ESCALATED = "dispute.escalated";
    public static final String KEY_CLOSED = "dispute.closed";
    public static final String KEY_REFUND_REQUESTED = "refund.requested";
    public static final String KEY_REFUND_COMPLETED = "refund.completed";
    public static final String KEY_REFUND_FAILED = "refund.failed";

    // Vendeur bloqué : publié par le service user (pas encore disponible dans ce dépôt)
    public static final String USER_EXCHANGE = "user.exchange";
    public static final String KEY_VENDOR_BLOCKED = "user.vendor.blocked";
    public static final String VENDOR_QUEUE = "dispute.vendor.queue";

    @Bean
    public TopicExchange disputeExchange() {
        return new TopicExchange(EXCHANGE, true, false);
    }

    @Bean
    public TopicExchange userExchange() {
        return new TopicExchange(USER_EXCHANGE, true, false);
    }

    @Bean
    public Queue notificationQueue() {
        return new Queue(NOTIFICATION_QUEUE, true);
    }

    @Bean
    public Queue adminQueue() {
        return new Queue(ADMIN_QUEUE, true);
    }

    @Bean
    public Queue refundReplyQueue() {
        return new Queue(REFUND_REPLY_QUEUE, true);
    }

    @Bean
    public Queue vendorQueue() {
        return new Queue(VENDOR_QUEUE, true);
    }

    @Bean
    public Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(disputeExchange()).with(ROUTING_PATTERN);
    }

    @Bean
    public Binding adminBinding() {
        return BindingBuilder.bind(adminQueue()).to(disputeExchange()).with(KEY_ESCALATED);
    }

    @Bean
    public Binding refundCompletedBinding() {
        return BindingBuilder.bind(refundReplyQueue()).to(disputeExchange()).with(KEY_REFUND_COMPLETED);
    }

    @Bean
    public Binding refundFailedBinding() {
        return BindingBuilder.bind(refundReplyQueue()).to(disputeExchange()).with(KEY_REFUND_FAILED);
    }

    @Bean
    public Binding vendorBlockedBinding() {
        return BindingBuilder.bind(vendorQueue()).to(userExchange()).with(KEY_VENDOR_BLOCKED);
    }
}
