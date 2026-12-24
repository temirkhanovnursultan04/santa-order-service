package kz.nurs.study.santaorderservice.async;

import kz.nurs.study.santaorderservice.dto.GiftOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/**
 * Вариант 2 — АСИНХРОННО.
 * POST /api/async/orders → сообщение в RabbitMQ → сразу 202 Accepted.
 * notification-service заберёт письмо из очереди, когда сможет — даже если сейчас выключен.
 */
@RestController
@RequestMapping("/api/async/orders")
public class AsyncOrderController {

    private static final Logger log = LoggerFactory.getLogger(AsyncOrderController.class);

    private final OrderPublisher publisher;

    public AsyncOrderController(OrderPublisher publisher) {
        this.publisher = publisher;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@RequestBody GiftOrder request) {
        GiftOrder order = new GiftOrder(UUID.randomUUID().toString(), request.childName(), request.city(), request.gift());
        long start = System.currentTimeMillis();
        publisher.publish(order);
        long waited = System.currentTimeMillis() - start;
        log.info("🎅 [ASYNC] Заказ {} отправлен в RabbitMQ за {} мс — ответ клиенту сразу", order.orderId(), waited);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(Map.of(
                "orderId", order.orderId(),
                "status", "ПРИНЯТ В ОБРАБОТКУ",
                "waitedMs", waited));
    }
}
