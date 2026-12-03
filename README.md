# Lab 10: Resilience (Resilience4j, ключ ідемпотентності, ShedLock)

## 1. Мета і що зроблено

Лаба захищає систему від трьох видів збоїв: недоступний або повільний сервіс B, повторений запит клієнта, два інстанси сервісу з одним розкладом.

| Частина | Де | Що робить |
|---|---|---|
| Resilience4j | `library-service`, пакет `remote.resilience` | обгортає три бізнес-дії з лаби 9 (`latest`, `onDate`, `activityOf`): повторні спроби, circuit breaker, fallback зі своїм винятком і відповіддю 503 |
| Ключ ідемпотентності | `library-service`, пакет `idempotency` | `POST /api/books` приймає заголовок `Idempotency-Key`; повторний запит із тим самим ключем отримує збережену відповідь, книга не створюється вдруге |
| ShedLock | `scheduler-service` | `@Scheduled` метод `CatalogReportTask` виконується лише на одному з двох інстансів; блокування зберігається в таблиці `shedlock` |

| Бізнес-дія (з лаби 9) | Порт | Захист |
|---|---|---|
| `GET /api/catalog/snapshots/latest` | `CatalogSnapshotLookup.latest` | retry + circuit breaker |
| `GET /api/catalog/snapshots/{date}` | `CatalogSnapshotLookup.onDate` | retry + circuit breaker |
| `GET /api/books/{id}/activity` | `BookActivityLookup.activityOf` | retry + circuit breaker |

## 2. Нові та змінені файли

| Файл | Призначення | Що змінилось |
|---|---|---|
| `pom.xml` | кореневий POM | версії `resilience4j.version`, `shedlock.version`, керування залежностями |
| `library-service/pom.xml` | залежності | `resilience4j-spring-boot3`, `spring-boot-starter-actuator` |
| `scheduler-service/pom.xml` | залежності | `shedlock-spring`, `shedlock-provider-jdbc-template` |
| `library-service/.../remote/resilience/ResilientCatalogSnapshotLookup.java` | декоратор порту `CatalogSnapshotLookup` | новий |
| `library-service/.../remote/resilience/ResilientBookActivityLookup.java` | декоратор порту `BookActivityLookup` | новий |
| `library-service/.../remote/resilience/ResilienceConfig.java` | реєструє декоратори як основні реалізації портів та логування подій | новий |
| `library-service/.../remote/resilience/ResilienceLogging.java` | записи в лог для кожної повторної спроби та зміни стану вимикача | новий |
| `library-service/.../exception/RemoteCircuitOpenException.java` | окремий виняток «вимикач розімкнений» | новий |
| `library-service/.../exception/RestExceptionHandler.java` | відповідь 503 для `RemoteCircuitOpenException` | додано обробник |
| `library-service/.../idempotency/*` | фільтр, сховище, налаштування | нові |
| `library-service/src/main/resources/db/changelog/changes/002-create-idempotency-records-table.yaml` | таблиця `idempotency_records` | новий |
| `library-service/src/main/resources/application.yml` | параметри стійкості та ідемпотентності | блоки `resilience4j` і `idempotency` |
| `scheduler-service/.../ShedLockConfig.java` | `LockProvider` на основі JDBC, увімкнення планувальника | новий |
| `scheduler-service/.../CatalogReportTask.java` | запланований метод під блокуванням | новий |
| `scheduler-service/src/main/resources/db/changelog/changes/005-create-shedlock-table.yaml` | таблиця `shedlock` | новий |
| `scheduler-service/src/main/resources/application.yml` | параметри завдання, ідентифікатор інстанса, DEBUG-логи ShedLock | блоки `scheduler`, `logging` |
| `postman/Library.lab10.postman_collection.json` | ручна перевірка | новий |

Контролери й сервіси (`CatalogInsightController`, `CatalogInsightService`, `BookRestController`) не змінювались і не знають про типи Resilience4j.

## 3. Як працює код і за що відповідає (простими словами)

**Resilience4j**

1. `CatalogInsightService` викликає порт так само, як у лабі 9. Порт тепер реалізує декоратор, який позначений `@Primary`.
2. Декоратор огортає адаптер (HTTP або gRPC) і має анотації `@Retry` та `@CircuitBreaker`.
3. Retry повторює виклик лише для `RemoteServiceUnavailableException` (відмова підключення, тайм-аут, 5xx). `RemoteDataNotFoundException` і `RemoteCircuitOpenException` не повторюються.
4. Circuit breaker рахує збої у ковзному вікні. Коли частка збоїв досягає порога, він розмикається, і наступні виклики відхиляються без звернення до сервісу B. Помилка «не знайдено» збоєм не вважається.
5. Після періоду очікування вимикач переходить у напіввідкритий стан, пропускає кілька пробних викликів і замикається, якщо вони успішні.
6. Коли виклик відхилено, fallback-метод кидає `RemoteCircuitOpenException`. `RestExceptionHandler` перетворює його на 503 з поясненням.
7. Усі числа (кількість спроб, пауза, розмір вікна, поріг, час у розімкненому стані, кількість пробних викликів) лежать у `application.yml` і мають змінні оточення.
8. Лог показує кожну повторну спробу (`Retry 'catalogRemote': attempt N of M failed ...`) і кожну зміну стану (`Circuit breaker 'catalogRemote' changed state: CLOSED -> OPEN`).

**Ключ ідемпотентності**

1. `IdempotencyFilter` стоїть після Spring Security і обробляє лише `POST /api/books`.
2. Без заголовка `Idempotency-Key` запит проходить як завжди.
3. З заголовком фільтр шукає збережену відповідь для пари «користувач + ключ». Якщо вона є, повертає її з заголовком `Idempotency-Replayed: true`, а контролер не викликається.
4. Якщо немає, фільтр резервує ключ у таблиці (унікальна пара `username`, `idempotency_key`) і виконує запит.
5. Відповідь зі статусом нижче 500 зберігається разом зі статусом, `Content-Type`, `Location` і тілом. Відповідь 5xx не зберігається, резервування знімається, тож клієнт може повторити запит.
6. Якщо такий самий ключ приходить, поки перший запит ще виконується, повертається 409. Резервування, яке «застрягло» довше за `idempotency.in-progress-timeout`, можна перехопити.
7. Ключ прив'язаний до імені користувача з токена: однаковий ключ від двох користувачів дає два окремі запити.

**ShedLock**

1. `CatalogReportTask.report()` має `@Scheduled` і `@SchedulerLock(name = "catalogReport")`.
2. Перед запуском ShedLock намагається записати блокування в таблицю `shedlock` (час береться з бази, `usingDbTime`).
3. Інстанс, якому вдалось, виконує метод. Інший інстанс бачить активне блокування і пропускає запуск.
4. `lockAtLeastFor` не дає другому інстансу виконати метод одразу після першого, `lockAtMostFor` знімає блокування, якщо інстанс впав.

## 4. Детальний опис кожного класу й методу

**library-service: `remote.resilience`**
- **`ResilientCatalogSnapshotLookup`**: реалізує `CatalogSnapshotLookup`. Методи `latest` та `onDate` мають `@Retry` і `@CircuitBreaker(name = "catalogRemote")` та делегують адаптеру. `latestRejected` і `onDateRejected` викликаються, коли вимикач розімкнений, і кидають `RemoteCircuitOpenException`.
- **`ResilientBookActivityLookup`**: те саме для `BookActivityLookup.activityOf`; `activityRejected` кидає `RemoteCircuitOpenException`.
- **`ResilienceConfig`**: бін `resilientCatalogSnapshotLookup` і `resilientBookActivityLookup` (`@Primary`, обгортають адаптери за іменами `catalogSnapshotLookup`, `bookActivityLookup`); бінни `RegistryEventConsumer` для логування.
- **`ResilienceLogging`**: `retryLogger` пише `WARN` на кожну повторну спробу та на вичерпання спроб; `circuitBreakerLogger` пише `WARN` на кожну зміну стану та на кожен відхилений виклик.

**library-service: `idempotency`**
- **`IdempotencyFilter`**: `shouldNotFilter` пропускає все, окрім `POST` на налаштований шлях. `doFilterInternal` реалізує відтворення, резервування, збереження й скидання. `ContentCachingResponseWrapper` дозволяє прочитати статус і тіло відповіді після всіх обробників винятків.
- **`IdempotencyStore`**: інтерфейс сховища: `findCompleted`, `tryClaim`, `complete`, `release`.
- **`JdbcIdempotencyStore`**: SQL-реалізація. `tryClaim` вставляє рядок з `ON CONFLICT DO NOTHING`, а якщо рядок існує і `IN_PROGRESS` застарів, перехоплює його.
- **`StoredResponse`**: статус, `Content-Type`, `Location`, тіло.
- **`IdempotencyProperties`**: `idempotency.path` (за замовчуванням `/api/books`) і `idempotency.in-progress-timeout`.
- **`IdempotencyConfig`**: створює сховище й фільтр.

**scheduler-service**
- **`ShedLockConfig`**: `@EnableScheduling`, `@EnableSchedulerLock`, бін `LockProvider` на `JdbcTemplateLockProvider` з часом бази даних.
- **`CatalogReportTask`**: `report()` рахує книги через `BookCountProvider` і пише в лог ідентифікатор інстанса та кількість. Інтервал і тривалості блокування беруться з `scheduler.catalog-report.*`.

## 5. Тести

Нових тестів: 50 (`library-service` 40, `scheduler-service` 10).

### library-service

| Клас | Тестів | Що перевіряє |
|---|---|---|
| `ResilientLookupTest` | 11 | повтор після тимчасових збоїв, вичерпання спроб, `NOT_FOUND` не повторюється, розмикання вимикача, відхилення без виклику сервісу, помилка «не знайдено» не розмикає вимикач, замикання після пробних викликів, логи спроб і змін стану |
| `IdempotencyFilterTest` | 12 | перший запит, повтор з тим самим ключем, різні користувачі, різні ключі, без ключа, 5xx не зберігається, 4xx зберігається, виняток знімає резервування, запит у процесі дає 409, неавтентифікований запит, GET не чіпається |
| `JdbcIdempotencyStoreTest` | 7 | SQL і параметри для резервування, перехоплення застарілого, збереження, видалення, пошук |
| `IdempotencyConfigTest` | 4 | значення за замовчуванням, привʼязка властивостей, `application.yml`, changelog |
| `ResilienceConfigDefaultsTest` | 4 | усі числові параметри в `application.yml` зі змінними оточення, винятки для retry і breaker |
| `RestExceptionHandlerTest` | 1 новий | 503 для `RemoteCircuitOpenException` |
| `CatalogInsightControllerTest` | 1 новий | 503 з поясненням при розімкненому вимикачі |

### scheduler-service

| Клас | Тестів | Що перевіряє |
|---|---|---|
| `CatalogReportTaskTest` | 4 | запис у лог, анотації `@Scheduled` і `@SchedulerLock`, другий виклик під блокуванням пропускається, два контексти з одним сховищем виконують метод один раз |
| `ShedLockConfigTest` | 6 | конфігурація, параметри з `application.yml`, таблиця `shedlock` |

## 6. Відповідність вимогам

| Вимога | Як виконано | Де видно |
|---|---|---|
| 1a. Декоратор порту, контролери без типів Resilience4j | `ResilientCatalogSnapshotLookup`, `ResilientBookActivityLookup` | `ResilientLookupTest`, `ExceptionBoundaryTest` |
| 1b. Retry лише для тимчасових помилок | `retry-exceptions`, `ignore-exceptions` | `ResilientLookupTest`, `ResilienceConfigDefaultsTest` |
| 1c. Circuit breaker, «не знайдено» не збій | `record-exceptions`, `ignore-exceptions` | `ResilientLookupTest` |
| 1d. Fallback, окремий виняток, 503 з поясненням | `RemoteCircuitOpenException`, `RestExceptionHandler` | `ResilientLookupTest`, `CatalogInsightControllerTest` |
| 1e. Параметри в YAML | блок `resilience4j` у `application.yml` | `ResilienceConfigDefaultsTest` |
| 1f. Логи спроб і змін стану | `ResilienceLogging` | `ResilientLookupTest`, консоль |
| 2a. `Idempotency-Key` на POST | `IdempotencyFilter` на `POST /api/books` | `IdempotencyFilterTest` |
| 2b. Повтор отримує збережену відповідь, без дубліката | `IdempotencyStore` | `IdempotencyFilterTest`, Postman 02-04 |
| 2c. Ключ прив'язаний до користувача, 5xx не зберігається, без заголовка як завжди | унікальна пара `username`, `idempotency_key` | `IdempotencyFilterTest` |
| 3a. Один `@Scheduled` метод | `CatalogReportTask.report` | `CatalogReportTaskTest` |
| 3b. ShedLock із блокуванням у БД | `ShedLockConfig`, таблиця `shedlock` | `CatalogReportTaskTest`, `ShedLockConfigTest` |
| 3c. Два інстанси, виконує один | один `lockProvider` на одну БД | два запуски `SchedulerApplication` |

## 7. Запуск і перевірка

```
mvn clean verify
```

Запуск у IDE: Postgres, Keycloak, RabbitMQ, потім `SchedulerApplication` і `LibraryApplication`.

Ручна перевірка (Postman `Library.lab10.postman_collection.json`):

1. Запити 01-09: створення книги з ключем, повтор з тим самим ключем (та сама відповідь, `Idempotency-Replayed: true`), у списку одна книга з таким ISBN, створення без ключа, знімок каталогу, 404 для невідомої дати.
2. Зупинити `SchedulerApplication`. Запит 10 двічі: у логах `LibraryApplication` записи про повторні спроби, потім про перехід вимикача в `OPEN`. Одразу після цього запит 11: 503 із повідомленням `circuit breaker is open`.
3. Через 10 секунд вимикач переходить у `HALF_OPEN`. Запустити `SchedulerApplication`, виконати запит 06: вимикач замикається, лог показує `HALF_OPEN -> CLOSED`.
4. ShedLock: запустити `SchedulerApplication` двічі. Для другого інстанса додати змінні оточення `SERVER_PORT=8082`, `INSTANCE_ID=instance-b` (для першого можна `INSTANCE_ID=instance-a`). Лише один інстанс пише `CatalogReportTask executed by instance ...`, другий пише в DEBUG-лозі `Not executing 'catalogReport'. It's locked.`. Рядки блокувань видно в базі: `select * from shedlock;`.

## 8. Обмеження та примітки

- Повторні спроби й circuit breaker охоплюють лише виклики з `library-service` до `scheduler-service`.
- Один вимикач `catalogRemote` на всі три дії: вони звертаються до одного сервісу.
- Сховище ідемпотентності не очищається автоматично; старі записи треба видаляти окремо.
- Ключ не перевіряє, чи збігається тіло повторного запиту з первинним: за тим самим ключем повертається збережена відповідь.
- Лише `POST /api/books` підтримує `Idempotency-Key`; шлях задається властивістю `idempotency.path`.
- Усі інстанси `scheduler-service` мають користуватись однією базою даних, інакше блокування не діє.
