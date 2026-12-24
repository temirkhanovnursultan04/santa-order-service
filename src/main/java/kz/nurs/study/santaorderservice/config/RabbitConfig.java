package kz.nurs.study.santaorderservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Схема RabbitMQ («топология»). Одинаковая в обоих сервисах:
 * кто стартует первым — тот и создаст exchange, очереди и связи.
 * Повторное объявление с теми же параметрами ничего не ломает.
 *
 *  santa-order-service ──(order.created)──▶ santa.orders.exchange ──▶ santa.notifications.queue ──▶ santa-notification-service
 *                                                                          │ ошибка обработки
 *                                                                          ▼
 *                                          santa.orders.dlx ──(order.dead)──▶ santa.notifications.dlq
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "santa.orders.exchange";
    public static final String QUEUE = "santa.notifications.queue";
    public static final String ROUTING_KEY = "order.created";

    public static final String DLX = "santa.orders.dlx";
    public static final String DLQ = "santa.notifications.dlq";
    public static final String DLQ_ROUTING_KEY = "order.dead";

    /** Сортировочный центр: direct — доставляет по точному routing key. */
    @Bean
    public DirectExchange ordersExchange() {
        return new DirectExchange(EXCHANGE);
    }

    /** Почтовый ящик сервиса уведомлений. durable — переживёт перезапуск RabbitMQ. */
    @Bean
    public Queue notificationsQueue() {
        return QueueBuilder.durable(QUEUE)
                .deadLetterExchange(DLX)              // куда отправлять «плохие» письма
                .deadLetterRoutingKey(DLQ_ROUTING_KEY)
                .build();
    }

    /** Связь: письма с ключом order.created из exchange попадают в нашу очередь. */
    @Bean
    public Binding notificationsBinding() {
        return BindingBuilder.bind(notificationsQueue()).to(ordersExchange()).with(ROUTING_KEY);
    }

    /** Dead Letter Exchange — «отдел недоставленных писем». */
    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX);
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(DLQ).build();
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue()).to(deadLetterExchange()).with(DLQ_ROUTING_KEY);
    }

    /** Письма передаём в JSON, а не в бинарном Java-формате: так их видно в веб-панели. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new JacksonJsonMessageConverter();
    }
}
