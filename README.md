# Lab 8: Message brokers (RabbitMQ, події між сервісами)

## 1. Мета і що зроблено

Два сервіси взаємодіють через брокер повідомлень RabbitMQ. `library-service` після успішної зміни каталогу публікує подію, `scheduler-service` отримує її та зберігає запис у журналі подій. Прямих HTTP-викликів між сервісами немає.

| Модуль | Роль | Порт |
|---|---|---|
| `common` | спільні обʼєкти: `BookDto`, `@ValidIsbn`, `BookEvent`, `BookEventType` | - |
| `library-service` | producer: публікує події про книги | 8080 |
| `scheduler-service` | consumer: приймає події, зберігає їх і віддає через endpoint | 8081 |
| `rabbitmq` | брокер повідомлень, панель керування | 5672, 15672 |

| Бізнес-дія | Подія | Routing key | Результат у `scheduler-service` |
|---|---|---|---|
| створення книги | `BOOK_CREATED` | `book.created` | запис у `book_event_log` |
| оновлення книги | `BOOK_UPDATED` | `book.updated` | запис у `book_event_log` |
| видалення книги | `BOOK_DELETED` | `book.deleted` | запис у `book_event_log` |

## 2. Нові та змінені файли

| Файл | Призначення | Що змінилось |
|---|---|---|
| `compose.yml` | Postgres, RabbitMQ, Keycloak, сервіси | перейменовано з `docker-compose.yml`, додано RabbitMQ та обидва сервіси (профіль `apps`) |
| `common/.../event/BookEvent.java`, `BookEventType.java` | спільний DTO події | нові |
| `library-service/.../messaging/RabbitConfig.java` | exchange, черги, JSON-конвертер | новий |
| `library-service/.../messaging/BookEventPublisher.java` | відправка події після commit | новий |
| `library-service/.../service/BookService.java` | бізнес-дії | публікує подію у `create`, `update`, `delete` |
| `library-service/src/main/resources/application.yml` | конфігурація | додано `spring.rabbitmq`, профіль `docker` |
| `scheduler-service/.../messaging/RabbitConfig.java` | та сама топологія на боці отримувача | новий |
| `scheduler-service/.../messaging/BookEventListener.java` | отримання повідомлень | новий |
| `scheduler-service/.../messaging/BookEventService.java` | ідемпотентне збереження | новий |
| `scheduler-service/.../messaging/BookEventRecord.java`, `BookEventRecordRepository.java` | журнал подій | нові |
| `scheduler-service/.../messaging/BookEventController.java` | `GET /api/admin/events` | новий |
| `scheduler-service/.../changes/004-create-book-event-log-table.yaml` | таблиця `book_event_log` | новий, підключений у master changelog |
| `scheduler-service/src/main/resources/application.yml` | конфігурація | додано `spring.rabbitmq`, повторні спроби, профіль `docker` |
| `library-service/pom.xml` | залежності | `spring-boot-starter-amqp` |
| `scheduler-service/pom.xml` | залежності | `spring-boot-starter-amqp`, `common` |
| `postman/Library.lab8.postman_collection.json` | перевірка обміну подіями | новий |

## 3. Як працює код і за що відповідає (простими словами)

1. Користувач створює, оновлює або видаляє книгу в `library-service`.
2. `BookService` усередині транзакції створює `BookEvent` з унікальним `eventId`.
3. `BookEventPublisher` чекає на commit. Якщо дія впала або транзакція відкотилась, нічого не відправляється.
4. Після commit подія у форматі JSON потрапляє в exchange `library.events`.
5. Exchange кладе її в довговічну чергу `scheduler.book-events` (шаблон `book.*`).
6. Якщо `scheduler-service` вимкнений, повідомлення чекають у черзі. Черга та повідомлення зберігаються на диску.
7. `BookEventListener` отримує подію, `BookEventService` зберігає її. Повтор із тим самим `eventId` ігнорується.
8. Якщо обробка падає, виконується до 5 спроб, далі повідомлення переходить у чергу `scheduler.book-events.dlq`.

## 4. Детальний опис кожного класу й методу

- **`BookEvent`**: `eventId`, `type`, `bookId`, `title`, `isbn`, `occurredAt`.
- **`BookEventType`**: `BOOK_CREATED`, `BOOK_UPDATED`, `BOOK_DELETED`.
- **`BookService.publishEvent`**: формує подію та передає її в `ApplicationEventPublisher`. Час береться з біна `Clock`.
- **`BookEventPublisher.publish`**: `@TransactionalEventListener(AFTER_COMMIT)`; відправляє подію через `RabbitTemplate`. Якщо брокер недоступний, помилка пишеться в лог, а запит користувача не падає.
- **`BookEventPublisher.routingKey`**: перетворює тип `BOOK_CREATED` на `book.created`.
- **`RabbitConfig`** (в обох сервісах): `bookEventsExchange`, `bookEventsQueue`, `bookEventsBinding`, `deadLetterExchange`, `deadLetterQueue`, `deadLetterBinding`, `messageConverter`. Топологію оголошують обидва сервіси, тому черга існує, навіть якщо отримувач ще не запускався.
- **`BookEventListener.onBookEvent`**: слухає чергу та викликає сервіс.
- **`BookEventService.register`**: перевіряє `eventId` і `type`; повертає `false` для вже обробленої події, інакше зберігає запис і повертає `true`.
- **`BookEventService.findAll`**: записи від найновішого.
- **`BookEventRecord`**: сутність таблиці `book_event_log`; колонка `event_id` унікальна.
- **`BookEventController.events`**: `GET /api/admin/events`, доступ лише для ADMIN.

## 5. Тести

Усього 197 тестів: `common` 9, `library-service` 129, `scheduler-service` 59. Нових 24.

### BookServiceTest (додано 5 тестів)

| Тест | Що перевіряє |
|---|---|
| `create_newIsbn_publishesSingleCreatedEvent` | одна подія `BOOK_CREATED` з даними книги |
| `update_existingBook_publishesSingleUpdatedEvent` | одна подія `BOOK_UPDATED` |
| `delete_existingId_publishesSingleDeletedEvent` | одна подія `BOOK_DELETED` |
| `create_duplicateIsbn_publishesNothing` | помилка створення: подій немає |
| `delete_missingId_publishesNothing` | помилка видалення: подій немає |

### BookEventPublisherTest

| Тест | Що перевіряє |
|---|---|
| `publish_transactionCommitted_sendsEventOnlyAfterCommit` | до commit відправки немає, після commit одна |
| `publish_transactionRolledBack_sendsNothing` | rollback: нічого не відправлено |
| `publish_actionThrows_sendsNothing` | виняток у дії: нічого не відправлено |
| `publish_brokerUnavailable_doesNotFailCommittedAction` | недоступний брокер не ламає дію |

### RabbitConfigTest (в обох сервісах, по 2 тести)

| Тест | Що перевіряє |
|---|---|
| `bookEventsQueue_declaration_isDurableWithDeadLetterExchange` | довговічні черга й exchange, налаштована DLQ |
| `messageConverter_bookEvent_survivesRoundTripAsPersistentMessage` | JSON туди й назад без втрат, повідомлення persistent |

### BookEventServiceTest

| Тест | Що перевіряє |
|---|---|
| `register_newEvent_savesRecord` | нова подія зберігається |
| `register_sameEventTwice_keepsSingleRecord` | повторна подія не змінює результат |
| `register_twoDifferentEvents_savesBoth` | дві різні події зберігаються обидві |
| `register_missingEventId_throwsAndSavesNothing` | некоректна подія відхиляється |

### BookEventListenerTest

| Тест | Що перевіряє |
|---|---|
| `onBookEvent_messageReceived_delegatesToService` | слухач передає подію в сервіс |

### BrokerAddressTest (в обох сервісах, по 3 тести)

| Тест | Що перевіряє |
|---|---|
| `rabbitHost_noVariable_defaultsToLocalhost` | без змінної середовища адреса `localhost` |
| `rabbitHost_variableSet_usesVariable` | адреса береться з `RABBITMQ_HOST` |
| `compose_serviceEnvironment_pointsToBrokerServiceName` | у `compose.yml` адреса дорівнює імені сервісу `rabbitmq` |

## 6. Відповідність Acceptance Criteria

| Сценарій | Як виконано | Де видно |
|---|---|---|
| 1. Одна дія, одна подія, видимий результат | `BookService`, `BookEventPublisher`, `BookEventListener` | `BookServiceTest`; `GET /api/admin/events` |
| 2. Помилка або rollback без події, публікація після commit | `@TransactionalEventListener(AFTER_COMMIT)` | `BookEventPublisherTest`, тести `publishesNothing` |
| 3. Без HTTP між сервісами та без залежності від класів producer | обмін лише через RabbitMQ, спільний тільки DTO в `common` | `mvn dependency:tree -pl scheduler-service` |
| 4. Consumer зупинений, події не губляться | довговічна черга, persistent повідомлення, том `rabbitmqdata` | `RabbitConfigTest`; ручна перевірка з розділу 7 |
| 5. Повторна подія не змінює результат | перевірка `eventId` та унікальна колонка | `BookEventServiceTest` |
| 6. Адреса брокера зі змінної середовища | `${RABBITMQ_HOST:localhost}`, у `compose.yml` `rabbitmq` | `BrokerAddressTest` |

## 7. Запуск і перевірка

```
mvn clean verify
mvn dependency:tree -pl scheduler-service
docker compose up -d
java -jar library-service/target/library-service.jar
java -jar scheduler-service/target/scheduler-service.jar
```

Запуск усього в Docker:
```
mvn clean package
docker compose --profile apps up -d --build
```

Перевірка вимкненого отримувача:

1. Зупинити `scheduler-service`.
2. Двічі створити книгу з різними ISBN.
3. У `http://localhost:15672` (library / library) черга `scheduler.book-events` показує 2 повідомлення.
4. Запустити `scheduler-service`.
5. `GET http://localhost:8081/api/admin/events` показує обидві події.

Postman: `Library.lab8.postman_collection.json` (8 запитів).

Результат `mvn clean verify`: тестів 197 (`common` 9, `library-service` 129, `scheduler-service` 59), Failures 0, Errors 0, BUILD SUCCESS. Збірка потребує JDK 17 або 21: з Java 26 тести з Mockito не проходять.

## 8. Обмеження та примітки

- Якщо недоступний сам брокер у момент публікації, подія не відправляється і лише логується. Повну гарантію дав би шаблон transactional outbox.
- Обидва сервіси ділять одну БД `library`.
- `RabbitConfig` продубльовано в сервісах, щоб `common` містив лише спільні обʼєкти.
- У профілі `docker` адреси Keycloak задано окремо; вихід з UI через Keycloak у цьому профілі не налаштований.
- Перед `docker compose --profile apps up` потрібно зібрати jar-файли.
