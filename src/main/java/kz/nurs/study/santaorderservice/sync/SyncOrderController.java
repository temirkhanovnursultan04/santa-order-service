package kz.nurs.study.santaorderservice.sync;

import kz.nurs.study.santaorderservice.dto.GiftOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.util.Map;
import java.util.UUID;

/**
 * Вариант 1 — СИНХРОННО.
 * POST /api/sync/orders → REST-вызов santa-notification-service → ответ клиенту.
 * Клиент ждёт, пока отработают ОБА сервиса. Упал notification-service — упал и заказ.
 */
@RestController
@RequestMapping("/api/sync/orders")
public class SyncOrderController {

    private static final Logger log = LoggerFactory.getLogger(SyncOrderController.class);

    private final NotificationClient notificationClient;

    public SyncOrderController(NotificationClient notificationClient) {
        this.notificationClient = notificationClient;
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(@RequestBody GiftOrder request) {
        GiftOrder order = new GiftOrder(UUID.randomUUID().toString(), request.childName(), request.city(), request.gift());
        long start = System.currentTimeMillis();
        log.info("🎅 [SYNC] Принят заказ {} — звоним в сервис уведомлений и ждём…", order.orderId());
        try {
            Map<?, ?> notification = notificationClient.send(order);
            long waited = System.currentTimeMillis() - start;
            log.info("🎅 [SYNC] Ответ получен через {} мс", waited);
            return ResponseEntity.ok(Map.of(
                    "orderId", order.orderId(),
                    "status", "ПРИНЯТ И УВЕДОМЛЁН",
                    "waitedMs", waited,
                    "notification", notification));
        } catch (ResourceAccessException e) {
            log.error("🎅 [SYNC] Сервис уведомлений недоступен — заказ {} потерян", order.orderId());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "orderId", order.orderId(),
                    "status", "НЕ ПРИНЯТ",
                    "error", "Сервис уведомлений недоступен. Попробуйте позже"));
        } catch (HttpClientErrorException e) {
            return ResponseEntity.status(e.getStatusCode()).body(Map.of(
                    "orderId", order.orderId(),
                    "status", "ОТКЛОНЁН",
                    "error", e.getResponseBodyAsString()));
        }
    }
}
