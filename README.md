# 🎅 santa-order-service — Почта Деда Мороза

Учебный проект к воркшопу «Почта подарков: микросервисы на RabbitMQ».

Два сервиса:

| Сервис | Порт | Роль |
|---|---|---|
| **santa-order-service** (этот) | 8080 | Дед Мороз: принимает заказ подарка и сообщает о нём сервису уведомлений |
| **santa-notification-service** | 8081 | Отправляет ребёнку уведомление «подарок летит» |

Один и тот же сценарий реализован **двумя способами** — в разных пакетах:

```
sync   — синхронно:  order-service ──HTTP POST──▶ notification-service   (ждём ответа)
async  — асинхронно: order-service ──▶ RabbitMQ ──▶ notification-service  (не ждём)
```

Базы данных нет — только REST и RabbitMQ.

---

## Структура

```
src/main/java/kz/nurs/study/santaorderservice/
├── config/RabbitConfig.java          схема RabbitMQ: exchange, очередь, DLQ, JSON-конвертер
├── dto/GiftOrder.java                письмо Деду Морозу (orderId, childName, city, gift)
├── sync/
│   ├── SyncOrderController.java      POST /api/sync/orders
│   └── NotificationClient.java       RestClient → notification-service
└── async/
    ├── AsyncOrderController.java     POST /api/async/orders
    └── OrderPublisher.java           RabbitTemplate.convertAndSend(...)
docker-compose.yml                    RabbitMQ с веб-панелью
postman/santa-workshop.postman_collection.json
```

---

## Что нужно установить

- JDK 25 и IntelliJ IDEA (Maven подтянет зависимости сам)
- Docker Desktop — для RabbitMQ
- Postman — чтобы дёргать ручки

---

## Шаг 1. Поднимаем RabbitMQ

### Вариант А — Docker (рекомендую)

В корне этого проекта:

```bash
docker compose up -d
```

Проверяем, что контейнер жив (`STATUS` должен стать `healthy` через 10–20 секунд):

```bash
docker ps
```

Открываем веб-панель: **http://localhost:15672**, логин **santa**, пароль **santa**.

| Порт | Для чего |
|---|---|
| 5672 | AMQP — сюда подключаются приложения |
| 15672 | веб-панель (management plugin) |

### Вариант Б — без Docker

- **macOS:** `brew install rabbitmq` → `brew services start rabbitmq`
- **Windows:** установить Erlang, затем RabbitMQ с rabbitmq.com
- **Linux (Ubuntu):** `sudo apt install rabbitmq-server`

Включить веб-панель и создать пользователя santa:

```bash
rabbitmq-plugins enable rabbitmq_management
rabbitmqctl add_user santa santa
rabbitmqctl set_user_tags santa administrator
rabbitmqctl set_permissions -p / santa ".*" ".*" ".*"
```

> Почему не `guest/guest`? Пользователь guest по умолчанию пускается только с localhost.
> Свой пользователь — нормальная практика и в учебном, и в боевом окружении.

---

## Шаг 2. Настройка RabbitMQ

**Руками ничего создавать не нужно.** Схема описана в `config/RabbitConfig.java` (она одинаковая в обоих сервисах),
и Spring создаст её при первом подключении:

| Что | Имя | Зачем |
|---|---|---|
| exchange (direct) | `santa.orders.exchange` | «сортировочный центр», сюда отправляет order-service |
| очередь (durable) | `santa.notifications.queue` | «почтовый ящик» notification-service |
| binding | ключ `order.created` | связывает exchange и очередь |
| exchange (direct) | `santa.orders.dlx` | Dead Letter Exchange — куда уходят «плохие» письма |
| очередь (durable) | `santa.notifications.dlq` | Dead Letter Queue — недоставленные письма |

Проверить: веб-панель → вкладки **Exchanges** и **Queues and Streams**.

Подключение приложения — в `src/main/resources/application.yaml`:

```yaml
spring:
  rabbitmq:
    host: localhost
    port: 5672
    username: santa
    password: santa
```

---

## Шаг 3. Запуск

1. `santa-notification-service` → `SantaNotificationServiceApplication` (порт **8081**)
2. `santa-order-service` → `SantaOrderServiceApplication` (порт **8080**)

В Postman: **Import** → файл `postman/santa-workshop.postman_collection.json`.

---

## Шаг 4. Сценарий демо

Тело запроса для всех заказов:

```json
{ "childName": "Алия", "city": "Алматы", "gift": "Санки" }
```

### 1. Синхронно — «позвонил и ждёшь»

| Действие | Что видим |
|---|---|
| `POST http://localhost:8080/api/sync/orders` | ответ через **~2 сек** (`waitedMs ≈ 2000`): order-service ждал notification-service |
| Останавливаем notification-service и повторяем | **503**, `"status": "НЕ ПРИНЯТ"` — заказ потерян |
| Заказ с пустым `city` | **400** — notification-service отклонил письмо |

### 2. Асинхронно — «бросил письмо в ящик»

| Действие | Что видим |
|---|---|
| `POST http://localhost:8080/api/async/orders` | **202 сразу** (`waitedMs` — единицы миллисекунд); уведомление появится в логе notification-service через 2 сек |
| Останавливаем notification-service, отправляем 5 заказов | все 5 — **202**. В панели: Queues → `santa.notifications.queue` → **Ready: 5**. Письма ждут |
| Запускаем notification-service | письма разбираются по одному (prefetch = 1, по 2 сек), Ready уменьшается до 0 |
| Заказ с пустым `city` | слушатель бросает `AmqpRejectAndDontRequeueException` → письмо в **santa.notifications.dlq**. Открыть очередь → **Get messages** → видно JSON |

---

## Как это работает

**Синхронно.** `SyncOrderController` → `NotificationClient` (RestClient) → `POST /api/notifications`.
Поток order-service заблокирован, пока notification-service не ответит.

**Асинхронно.**
1. `AsyncOrderController` → `OrderPublisher` → `rabbitTemplate.convertAndSend("santa.orders.exchange", "order.created", order)`.
2. `JacksonJsonMessageConverter` превращает `GiftOrder` в JSON; сообщение по умолчанию persistent.
3. Exchange смотрит на routing key `order.created` и кладёт сообщение в `santa.notifications.queue`.
4. В notification-service `@RabbitListener` получает письмо. Метод завершился без ошибок → **ack** → RabbitMQ удаляет сообщение.
5. Ошибка → **reject без повторной постановки** → очередь пересылает письмо в DLX → `santa.notifications.dlq`.

---

## Полезные команды

```bash
docker compose logs -f rabbitmq   # логи брокера
docker compose stop               # остановить (данные сохранятся)
docker compose down -v            # удалить контейнер и все очереди с сообщениями
```

## Частые проблемы

| Ошибка | Что делать |
|---|---|
| `Connection refused` на 5672 | RabbitMQ не запущен — `docker compose up -d` |
| `ACCESS_REFUSED - Login was refused` | неверный логин/пароль: проверьте `application.yaml` и `docker-compose.yml` |
| Порт 5672 или 15672 занят | остановите другой RabbitMQ или поменяйте порт слева в `ports` |
