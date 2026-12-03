# Lab 9: Interservice communication (HTTP та gRPC, один інтерфейс)

## 1. Мета і що зроблено

`library-service` (сервіс A) отримує дані, якими володіє `scheduler-service` (сервіс B): знімки каталогу та журнал подій книг. `scheduler-service` віддає ці дані двома способами: REST-ендпоінтом і gRPC-методом. `library-service` звертається до них через власні інтерфейси («порти»). Який адаптер працює, визначає властивість `catalog.remote.adapter`.

| Модуль | Роль | Порти |
|---|---|---|
| `common` | спільні обʼєкти: `BookDto`, `@ValidIsbn`, `BookEvent` | - |
| `contracts` | один файл `catalog_lookup.proto`; Java-класи генеруються під час збірки | - |
| `library-service` | сервіс A: клієнт HTTP і gRPC, порти, обробка помилок | 8080 |
| `scheduler-service` | сервіс B: REST `/internal/catalog/**` і gRPC-сервер | 8081, 9090 |

| Бізнес-дія в сервісі A | Порт | Дані сервісу B |
|---|---|---|
| `GET /api/catalog/snapshots/latest` - останній знімок каталогу | `CatalogSnapshotLookup.latest` | таблиця `catalog_snapshots` |
| `GET /api/catalog/snapshots/{date}` - знімок на дату | `CatalogSnapshotLookup.onDate` | таблиця `catalog_snapshots` |
| `GET /api/books/{id}/activity` - кількість подій книги й остання подія | `BookActivityLookup.activityOf` | таблиця `book_event_log` |

## 2. Нові та змінені файли

| Файл | Призначення | Що змінилось |
|---|---|---|
| `pom.xml` | кореневий POM | модуль `contracts`, версії `grpc.version` і `protobuf.version`, імпорт `grpc-bom` |
| `contracts/pom.xml` | збірка контракту | генерація Java-класів плагіном `protobuf-maven-plugin` |
| `contracts/src/main/proto/catalog_lookup.proto` | контракт | новий: сервіс `CatalogLookup`, 3 методи rpc |
| `library-service/pom.xml`, `scheduler-service/pom.xml` | залежності | `contracts`, `grpc-netty-shaded`, `grpc-inprocess` (тести) |
| `library-service/.../remote/*` | порти, види даних, конфігурація, вибір адаптера | нові |
| `library-service/.../remote/http/*` | HTTP-адаптер на `@HttpExchange` | нові |
| `library-service/.../remote/grpc/*` | gRPC-адаптер | нові |
| `library-service/.../exception/RemoteDataNotFoundException.java`, `RemoteServiceUnavailableException.java` | власні винятки | нові |
| `library-service/.../exception/RestExceptionHandler.java` | відповіді 404 і 503 | додано два обробники |
| `library-service/.../service/CatalogInsightService.java` | бізнес-логіка поверх портів | новий |
| `library-service/.../controller/CatalogInsightController.java` | три ендпоінти | новий |
| `library-service/src/main/resources/application.yml` | конфігурація клієнта | блок `catalog.remote` |
| `scheduler-service/.../lookup/*` | вибірка даних, REST `/internal/catalog/**` | нові |
| `scheduler-service/.../grpc/*` | gRPC-сервер і його життєвий цикл | нові |
| `scheduler-service/.../CatalogSnapshotRepository.java`, `messaging/BookEventRecordRepository.java` | нові запити | додано методи |
| `scheduler-service/.../security/SecurityConfig.java` | доступ | `/internal/**` без токена |
| `scheduler-service/src/main/resources/application.yml` | конфігурація сервера | блок `grpc.server` |
| `compose.yml` | змінні оточення | адреси сервісу B, `GRPC_SERVER_ENABLED`, порт 9090 |
| `postman/Library.lab9.postman_collection.json` | перевірка | новий |

## 3. Як працює код і за що відповідає (простими словами)

1. Користувач викликає ендпоінт у `library-service`, наприклад `GET /api/books/7/activity`.
2. `CatalogInsightController` передає запит у `CatalogInsightService`. Для активності книги сервіс спершу перевіряє, що книга є в локальній базі.
3. Сервіс викликає порт (`BookActivityLookup`). Він не знає, HTTP це чи gRPC.
4. Під час запуску за властивістю `catalog.remote.adapter` підключається один з двох адаптерів. Невідоме значення зупиняє запуск з помилкою.
5. HTTP-адаптер викликає `GET /internal/catalog/...` у `scheduler-service` із заданими тайм-аутами підключення та читання.
6. gRPC-адаптер викликає rpc з `deadline` на кожен виклик.
7. `scheduler-service` бере дані з бази через `CatalogLookupService`. Обидва транспорти використовують один і той самий сервіс.
8. Якщо даних немає, REST повертає 404, gRPC повертає `NOT_FOUND`. Адаптер перетворює це на `RemoteDataNotFoundException`.
9. Недоступність (відмова підключення, тайм-аут, `deadline`, 5xx, будь-який статус крім `NOT_FOUND`) стає `RemoteServiceUnavailableException`.
10. `RestExceptionHandler` перетворює ці винятки на відповіді 404 і 503. Решта коду бачить лише власні винятки.

## 4. Детальний опис кожного класу й методу

**Контракт**
- **`catalog_lookup.proto`**: сервіс `CatalogLookup` з методами `GetLatestSnapshot`, `GetSnapshotByDate`, `GetBookActivity` і повідомленнями запитів та відповідей. Дати передаються текстом ISO.

**library-service**
- **`CatalogSnapshotLookup`**, **`BookActivityLookup`**: порти. Їх використовують сервіс і контролер, а не клієнти.
- **`CatalogSnapshotView`**, **`BookActivityView`**: власні види даних. Імена полів збігаються з JSON сервісу B.
- **`CatalogHttpApi`**: декларативний HTTP-клієнт (`@HttpExchange`, `@GetExchange`).
- **`HttpAdapterConfiguration.catalogHttpApi`**: створює `RestClient` із `SimpleClientHttpRequestFactory`; тайм-аути підключення та читання беруться з конфігурації. Активна, якщо `catalog.remote.adapter=http` (значення за замовчуванням).
- **`HttpCatalogSnapshotLookup`**, **`HttpBookActivityLookup`**: HTTP-адаптери портів.
- **`HttpErrorTranslator.translate`**: 404 перетворює на `RemoteDataNotFoundException`, будь-яку іншу помилку клієнта на `RemoteServiceUnavailableException`.
- **`GrpcAdapterConfiguration`**: створює `ManagedChannel` за адресою з конфігурації та blocking stub. Активна, якщо `catalog.remote.adapter=grpc`. Канал закривається разом із застосунком.
- **`GrpcCatalogSnapshotLookup`**, **`GrpcBookActivityLookup`**: gRPC-адаптери портів; кожен виклик іде через `withDeadlineAfter`.
- **`GrpcErrorTranslator.translate`**: `NOT_FOUND` перетворює на `RemoteDataNotFoundException`, решту кодів на `RemoteServiceUnavailableException`.
- **`ClientAdapter.from`**: розбирає значення властивості; невідоме значення викликає `IllegalStateException`.
- **`RemoteCatalogProperties`**: прив'язка властивостей `catalog.remote.*`; без значення адаптер дорівнює `http`.
- **`RemoteCatalogConfig.selectedClientAdapter`**: перевіряє значення під час запуску, тому помилка зупиняє застосунок.
- **`CatalogInsightService`**: `latestSnapshot`, `snapshotOn`, `bookActivity` (перед запитом перевіряє існування книги через `BookService`).
- **`CatalogInsightController`**: три ендпоінти з таблиці розділу 1.
- **`RestExceptionHandler.handleRemoteNotFound`** і **`handleRemoteUnavailable`**: відповіді 404 і 503.

**scheduler-service**
- **`CatalogLookupService`**: `latestSnapshot`, `snapshotOn`, `activityOf`; повертають `Optional`.
- **`InternalCatalogController`**: REST `/internal/catalog/snapshots/latest`, `/snapshots/{date}`, `/books/{bookId}/activity`; порожній результат дає 404.
- **`CatalogLookupGrpcService`**: реалізація rpc; порожній результат дає `Status.NOT_FOUND`, некоректна дата дає `INVALID_ARGUMENT`.
- **`GrpcServerLifecycle`**: `SmartLifecycle`; сервер стартує й зупиняється разом із застосунком.
- **`GrpcServerConfiguration`**: створюється лише за `grpc.server.enabled=true`; порт з `grpc.server.port`.

## 5. Тести

Нових тестів: 80 (`library-service` 50, `scheduler-service` 30).

### library-service

| Клас | Тестів | Що перевіряє |
|---|---|---|
| `ClientAdapterTest` | 5 | розбір значення, невідоме значення, значення за замовчуванням |
| `RemoteCatalogConfigTest` | 4 | вибір HTTP або gRPC для обох портів, збій запуску з невідомим значенням |
| `HttpCatalogLookupTest` | 10 | відповіді 200, 404, 500, 503, 403; відмова підключення; тайм-аут читання |
| `GrpcCatalogLookupTest` | 10 | відповіді, `NOT_FOUND`, `INTERNAL`, `UNAVAILABLE`, `INVALID_ARGUMENT`, `deadline`, відмова підключення |
| `ExceptionBoundaryTest` | 1 | поза пакетами адаптерів немає `RestClientException`, `StatusRuntimeException`, `io.grpc` |
| `CatalogInsightServiceTest` | 4 | делегування портам; невідома книга не викликає порт |
| `CatalogInsightControllerTest` | 7 | коди 200, 400, 404, 503 |
| `RemoteConfigDefaultsTest` | 7 | значення за замовчуванням, змінні оточення, `compose.yml`, явні тайм-аути |
| `RestExceptionHandlerTest` | 2 нові | 404 і 503 для власних винятків |

### scheduler-service

| Клас | Тестів | Що перевіряє |
|---|---|---|
| `CatalogLookupServiceTest` | 6 | знімки й активність книги, порожні результати |
| `InternalCatalogControllerTest` | 7 | коди 200, 400, 404 і тіло відповіді |
| `CatalogLookupGrpcServiceTest` | 7 | відповіді rpc, `NOT_FOUND`, `INVALID_ARGUMENT` |
| `GrpcServerLifecycleTest` | 3 | запуск і зупинка сервера |
| `GrpcServerConfigurationTest` | 4 | сервер вимкнений за замовчуванням; стартує й зупиняється разом із контекстом |
| `GrpcServerDefaultsTest` | 3 | `grpc.server.enabled=false`, порт 9090, змінна `GRPC_SERVER_ENABLED` |

## 6. Відповідність вимогам

| Вимога | Як виконано | Де видно |
|---|---|---|
| 1. Декларативний HTTP-клієнт | `CatalogHttpApi` на `@HttpExchange` | `HttpCatalogLookupTest` |
| 2. 2-3 порти | `CatalogSnapshotLookup`, `BookActivityLookup` | `CatalogInsightServiceTest` |
| 3. Один `.proto` у модулі контрактів, класи не в репозиторії | `contracts`, генерація в `target/` | `mvn clean verify` |
| 4. gRPC-сервер: життєвий цикл, вимкнений за замовчуванням, `NOT_FOUND` | `GrpcServerLifecycle`, `grpc.server.enabled` | `GrpcServerLifecycleTest`, `GrpcServerConfigurationTest`, `CatalogLookupGrpcServiceTest` |
| 5. gRPC-клієнт як другий адаптер, канал з конфігурації, `deadline` | `GrpcAdapterConfiguration`, `withDeadlineAfter` | `GrpcCatalogLookupTest` |
| 6. Вибір адаптера властивістю, невідоме значення зупиняє запуск | `ClientAdapter`, `RemoteCatalogConfig` | `RemoteCatalogConfigTest` |
| 7. Адреси з властивостей зі змінними оточення | `SCHEDULER_HTTP_URL`, `SCHEDULER_GRPC_TARGET` | `RemoteConfigDefaultsTest` |
| 8. Явні тайм-аути та `deadline` | `catalog.remote.http.*-timeout`, `catalog.remote.grpc.deadline` | `HttpCatalogLookupTest`, `GrpcCatalogLookupTest` |
| 9. Єдина обробка помилок, 404 і 503 | `*ErrorTranslator`, `RestExceptionHandler` | `ExceptionBoundaryTest`, `CatalogInsightControllerTest` |

## 7. Запуск і перевірка

```
mvn clean verify
```

У IntelliJ після першого відкриття: Maven, **Reload All Maven Projects**, потім **Generate Sources and Update Folders**, щоб підтягнулись згенеровані класи з `contracts/target`.

Запуск у IDE: Postgres, Keycloak, потім `SchedulerApplication` і `LibraryApplication`. Для gRPC-режиму:

| Сервіс | Змінна оточення |
|---|---|
| `SchedulerApplication` | `GRPC_SERVER_ENABLED=true` |
| `LibraryApplication` | `CATALOG_CLIENT_ADAPTER=grpc` |

Запуск у Docker:
```
mvn clean package
docker compose --profile apps up -d --build
```

Ручна перевірка (Postman `Library.lab9.postman_collection.json`):

1. Режим `http` (за замовчуванням): запити 01-08 мають пройти успішно (між запитами 1 с, бо події доходять асинхронно).
2. Перезапустити обидва сервіси в режимі gRPC і повторити запити 01-08: відповіді ті самі.
3. Зупинити `scheduler-service`, виконати запит 09: відповідь 503.
4. Запустити `LibraryApplication` з `CATALOG_CLIENT_ADAPTER=ftp`: застосунок завершується з помилкою `Unknown value 'ftp'`.

## 8. Обмеження та примітки

- `/internal/**` у `scheduler-service` відкритий без токена (gRPC теж без автентифікації). Це внутрішні адреси, які не слід публікувати назовні.
- gRPC працює без TLS (`usePlaintext`).
- Повторних спроб і circuit breaker немає: виклик завершується помилкою після тайм-ауту, і клієнт отримує 503.
- Кількість подій книги береться з журналу, який наповнює RabbitMQ (лаба 8); подія доходить із невеликою затримкою.
- Генерація gRPC-класів потребує завантаження `protoc` з Maven Central під час першої збірки.
