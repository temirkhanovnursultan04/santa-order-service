package kz.nurs.study.santaorderservice.async;

import kz.nurs.study.santaorderservice.config.RabbitConfig;
import kz.nurs.study.santaorderservice.dto.GiftOrder;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

/** Асинхронно: «бросаем письмо в почтовый ящик» и не ждём, кто и когда его прочитает. */
@Component
public class OrderPublisher {

    private final RabbitTemplate rabbitTemplate;

    public OrderPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publish(GiftOrder order) {
        // exchange + routing key → RabbitMQ сам решит, в какую очередь положить
        rabbitTemplate.convertAndSend(RabbitConfig.EXCHANGE, RabbitConfig.ROUTING_KEY, order);
    }
}
