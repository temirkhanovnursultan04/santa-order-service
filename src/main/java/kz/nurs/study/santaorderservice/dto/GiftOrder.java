package kz.nurs.study.santaorderservice.dto;

/**
 * Письмо Деду Морозу — одно и то же для REST и для RabbitMQ.
 *
 * @param orderId   номер заказа (проставляет santa-order-service)
 * @param childName имя ребёнка
 * @param city      город доставки
 * @param gift      подарок
 */
public record GiftOrder(String orderId, String childName, String city, String gift) {
}
