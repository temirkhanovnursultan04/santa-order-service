package kz.nurs.study.santaorderservice.sync;

import kz.nurs.study.santaorderservice.dto.GiftOrder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/** Синхронно: «звоним» сервису уведомлений по HTTP и ждём ответа. */
@Component
public class NotificationClient {

    private final RestClient restClient;

    public NotificationClient(@Value("${app.notification-service.url}") String baseUrl) {
        this.restClient = RestClient.create(baseUrl);
    }

    public Map<?, ?> send(GiftOrder order) {
        return restClient.post()
                .uri("/api/notifications")
                .body(order)
                .retrieve()
                .body(Map.class);   // поток стоит здесь, пока notification-service не ответит
    }
}
