# Lab 11: Аудит змін (Spring Data Auditing, Hibernate Envers) і пакетний імпорт (Spring Batch)

## 1. Мета і що зроблено

Лаба додає в `library-service` відстеження того, хто і коли змінив дані, повну історію версій і імпорт каталогу з CSV-файлу.

| Частина | Що робить |
|---|---|
| Поля аудиту | три сутності (`Book`, `Category`, `Publisher`) мають `createdAt`, `createdBy`, `updatedAt`, `updatedBy`; заповнюються автоматично |
| Автор зміни | береться з `SecurityContext`; якщо користувача немає, збереження зупиняється з явною помилкою |
| Історія версій | Hibernate Envers пише кожну зміну в таблиці `*_aud` з номером версії, автором і часом |
| Читання історії | `GET /api/admin/history/{books\|categories\|publishers}/{id}` (лише ADMIN) |
| Імпорт | Spring Batch читає CSV шматками (chunk), перевіряє рядки, створює нові книги, оновлює змінені, пропускає незмінені |
| Запуск імпорту | `POST /api/admin/imports/catalog` повертає 202 і номер запуску; `GET /api/admin/imports/{id}` показує лічильники |
| Схема БД | таблиці аудиту, Envers і Spring Batch створює Liquibase; Hibernate лише перевіряє (`ddl-auto: validate`), Spring Batch схему сам не створює |

Обрані сутності для аудиту: `Book`, нова `Category`, новий `Publisher`. Необов'язкове завдання з тригерами БД (завдання 14) не виконувалось.

## 2. Нові та змінені файли

| Файл | Призначення | Що змінилось |
|---|---|---|
| `library-service/pom.xml` | залежності | `hibernate-envers`, `spring-boot-starter-batch` |
| `.../library/audit/AuditableEntity.java` | базовий клас із чотирма полями аудиту | новий |
| `.../library/audit/CurrentAuditor.java` | поточний користувач із `SecurityContext` | новий |
| `.../library/audit/AuditingConfig.java` | `@EnableJpaAuditing`, бін `AuditorAware` | новий |
| `.../library/audit/AuditRevision.java`, `AuditRevisionListener.java` | власна сутність версії (таблиця `revinfo`) з автором | нові |
| `.../library/audit/HistoryService.java`, `RevisionEntry.java`, `BookVersion.java`, `NamedVersion.java` | читання історії через `AuditReader` | нові |
| `.../controller/HistoryController.java` | ендпоінти історії | новий |
| `.../entity/Book.java` | успадковує `AuditableEntity`, `@Audited`, зв'язки з `Category` і `Publisher`, поле `copies` | змінений |
| `.../entity/Category.java`, `Publisher.java` | нові сутності | нові |
| `.../repository/CategoryRepository.java`, `PublisherRepository.java`, `BookRepository.java` | пошук за назвою та за ISBN | нові / доданий метод |
| `.../mapper/BookMapper.java` | нові поля ігноруються при відображенні DTO | змінений |
| `.../library/imports/*` | усе для пакетного імпорту (див. розділ 4) | нові |
| `.../controller/CatalogImportController.java` | запуск і статус імпорту | новий |
| `.../exception/*Import*Exception.java` | винятки імпорту (400, 404, 409) | нові |
| `.../exception/RestExceptionHandler.java` | відповіді 400, 404, 409 для імпорту; нові контролери | змінений |
| `db/changelog/changes/003..007-*.yaml` | таблиці `categories`, `publishers`, колонки аудиту в `books`, таблиці Envers, схема Spring Batch, `007` робить `START_TIME` кроку необов'язковою | нові |
| `db/changelog/sql/spring-batch-schema-postgresql.sql` | схема Spring Batch для Postgres | новий |
| `db/changelog/db.changelog-master.yaml` | підключення нових міграцій | змінений |
| `application.yml` | властивості Envers, `spring.batch.*`, блок `catalog.import` | змінений |
| `samples/import/*.csv` | чотири приклади файлів для імпорту | нові |
| `postman/Library.lab11.postman_collection.json` | ручна перевірка | новий |
| `labs/Lab_11_Auditing.pdf` | умова лаби | новий |

## 3. Як працює код і за що відповідає (простими словами)

**Поля аудиту**

1. Кожна з трьох сутностей успадковує `AuditableEntity`. Перед збереженням Spring Data сам ставить `createdAt`, `createdBy`, а при кожній зміні оновлює `updatedAt`, `updatedBy`.
2. Ім'я автора Spring Data питає в бінa `AuditorAware`, який викликає `CurrentAuditor.require()`.
3. `CurrentAuditor.require()` бере ім'я з `SecurityContext` (для JWT це `preferred_username`). Якщо автентифікації немає або вона анонімна, кидається `IllegalStateException` з поясненням, що код поза запитом має сам задати особу. Тому рядок без автора в таблиці не з'явиться.

**Історія (Envers)**

1. Класи з `@Audited` Envers відстежує сам: при кожному збереженні, зміні або видаленні в таблицю `*_aud` пишеться знімок рядка, а в `revinfo` пишеться версія з часом.
2. Власна сутність версії `AuditRevision` додає колонку `changed_by`; її заповнює `AuditRevisionListener` тим самим `CurrentAuditor`.
3. Поле `Book.copies` позначене `@NotAudited`: кількість примірників змінюється при кожній видачі й надходженні, це робочий лічильник, а не цінна історія. Інакше таблиця `books_aud` швидко роздулась би службовими змінами.
4. Поля `createdAt`, `createdBy`, `updatedAt`, `updatedBy` у `*_aud` не копіюються: автор і час уже є у `revinfo`.
5. `HistoryService` читає версії через `AuditReader`: повертає від найстарішої до найновішої, для кожної тип (`ADD`, `MOD`, `DEL`), час, автора і стан сутності.

**Імпорт CSV (Spring Batch)**

1. `POST /api/admin/imports/catalog` приймає `{"file": "...", "rerun": false}`. Ім'я файлу перевіряє `ImportFileResolver`.
2. `CatalogImportService` запускає завдання асинхронно на власному пулі потоків і відразу повертає 202 з номером запуску.
3. Крок працює шматками: reader читає рядок за рядком, processor перевіряє й вирішує, що робити, writer зберігає шматок однією транзакцією. Розмір шматка береться з `catalog.import.chunk-size`.
4. Processor: перевіряє ISBN, назву, автора, рік, категорію, видавця, кількість примірників; шукає або створює категорію й видавця; якщо книги з таким ISBN немає, створює нову; якщо є й дані змінились, оновлює; якщо без змін, повертає `null`, і Spring Batch рахує рядок як відфільтрований.
5. Погані рядки не зупиняють імпорт: вони пропускаються до ліміту `catalog.import.skip-limit`. Кожен пропуск пишеться в лог з номером рядка файлу й причиною. Якщо пропусків більше за ліміт, крок завершується статусом `FAILED`.
6. Перед запуском завдання `CatalogImportJobListener` кладе в `SecurityContext` особу `batch:catalogImport`, після завершення очищає. Тому в аудиті змін від імпорту автор `batch:catalogImport`, а не людина, що натиснула запуск; людина зберігається у нетотожному параметрі `requestedBy`.
7. Повторний запуск того самого файлу відхиляється з 409, бо параметр `file` визначає екземпляр завдання, а він уже завершений. Свідомий повтор: `"rerun": true` додає тотожний параметр `run.id`.
8. `GET /api/admin/imports/{id}` показує статус та лічильники `read`, `write`, `filter`, `skip`, `commits`, `rollbacks`.

**Захист імені файлу**

`ImportFileResolver` відхиляє порожнє ім'я, ім'я з `/`, `\`, `..`, не `.csv`, а також файл, чия реальна адреса (після розкриття символічних посилань) лежить поза каталогом імпорту. Каталог задається `catalog.import.directory`.

**Міграції**

Усі таблиці створює Liquibase (`003`-`007`). Для існуючих рядків `books` колонки аудиту отримують значення за замовчуванням (`migration`, поточний час). Схема Spring Batch лежить у `.sql`-файлі й підключена changeSet-ом `006`; `spring.batch.jdbc.initialize-schema: never`.

## 4. Детальний опис кожного класу й методу

**Пакет `audit`**
- **`AuditableEntity`**: `@MappedSuperclass` із `@EntityListeners(AuditingEntityListener.class)`; поля з `@CreatedDate`, `@CreatedBy`, `@LastModifiedDate`, `@LastModifiedBy`; колонки `created_*` мають `updatable = false`.
- **`CurrentAuditor.require()`**: повертає ім'я автентифікованого користувача або кидає `IllegalStateException`.
- **`AuditingConfig`**: вмикає аудит JPA; бін `auditorAware` повертає `Optional.of(CurrentAuditor.require())`.
- **`AuditRevision`**: сутність `revinfo` (`id`, `revision_timestamp`, `changed_by`).
- **`AuditRevisionListener.newRevision`**: записує автора версії.
- **`HistoryService`**: `bookHistory`, `categoryHistory`, `publisherHistory` формують список `RevisionEntry`; для видалення стан порожній.
- **`RevisionEntry<T>`**: `revision`, `type`, `changedAt`, `changedBy`, `state`.

**Пакет `imports`**
- **`CatalogRow`**: один рядок файлу разом із номером рядка.
- **`CatalogRowReader.create`**: `FlatFileItemReader` з комами, пропуском заголовка й `LineMapper`, який дописує номер рядка.
- **`CatalogRowProcessor.process`**: перевірка, виявлення дубліката ISBN всередині файлу, пошук або створення довідників, вирішення «нова / оновлена / без змін».
- **`InvalidCatalogRowException`**: причина й номер рядка; такий виняток пропускається.
- **`CatalogImportSkipListener`**: `onSkipInRead`, `onSkipInProcess`, `onSkipInWrite` пишуть `WARN` з номером рядка та причиною.
- **`CatalogImportJobListener`**: `beforeJob` ставить особу `batch:catalogImport`, `afterJob` очищає.
- **`CatalogImportJobConfig`**: завдання `catalogImport`, крок `catalogImportStep`, `JpaItemWriter`, відмовостійкість (`skip` для помилок читання, перевірки, цілісності даних), `@StepScope` для reader і processor.
- **`CatalogImportExecutor`**: пул потоків для запусків.
- **`CatalogImportService`**: `start` (параметри, `run.id` для повтору, переклад винятків Spring Batch у 409), `status` (підсумок лічильників; невідомий номер дає 404).
- **`CatalogImportProperties`**: `catalog.import.*`.
- **`ImportFileResolver.resolve`**: перевірка імені файлу.

**Контролери:** `CatalogImportController` (`POST /api/admin/imports/catalog` → 202 + `Location`; `GET /api/admin/imports/{executionId}`), `HistoryController` (три `GET`).

Обидва під `/api/admin/**`, тому вимагають ролі ADMIN у наявному ланцюжку безпеки.

## 5. Тести

Написано 72 тестові методи (частина параметризована й виконується кілька разів, тож лічильник у виводі Maven буде більшим).

| Клас | Методів | Що перевіряє |
|---|---|---|
| `CurrentAuditorTest` | 4 | користувач, відсутня, анонімна й неавтентифікована особа |
| `AuditingConfigTest` | 3 | анотація `@EnableJpaAuditing`, `AuditorAware` для користувача та без нього |
| `AuditRevisionListenerTest` | 2 | автор у версії, помилка без користувача |
| `AuditMappingTest` | 5 | анотації полів аудиту, `@Audited` на трьох сутностях, `@NotAudited` на `copies` |
| `ImportFileResolverTest` | 8 | коректний файл, `../`, роздільники, порожнє ім'я, не `.csv`, відсутній файл, каталог, символічне посилання назовні |
| `CatalogRowReaderTest` | 5 | відображення колонок, номери рядків, помилка кількості колонок, нечисловий рік, лише заголовок |
| `CatalogRowProcessorTest` | 14 | нова, оновлена, без змін, створення довідників, поганий ISBN, порожні поля, від'ємна кількість, дублікат у файлі |
| `CatalogImportSkipListenerTest` | 3 | лог із номером рядка й причиною для читання, обробки, запису |
| `CatalogImportJobListenerTest` | 2 | особа `batch:catalogImport` у завданні, очищення після нього |
| `CatalogImportServiceTest` | 7 | параметри, `rerun`, 409 для завершеного й запущеного, traversal не запускає завдання, лічильники, 404 |
| `CatalogImportControllerTest` | 7 | 202 + `Location`, `rerun`, 400, 409, статус, 404 |
| `HistoryControllerTest` | 3 | відповіді історії книги, категорії, видавця |
| `ImportConfigDefaultsTest` | 9 | значення в `application.yml`, підключення міграцій, таблиці Envers і Spring Batch |

Усі тести без бази даних і без Docker. Результат `mvn clean verify` (кількість `Tests run`) треба підставити сюди після локальної збірки: у хмарному середовищі, де готувався код, залежності Maven були недоступні, тож збірка там не запускалась.

## 6. Відповідність вимогам

| Вимога | Як виконано | Де видно |
|---|---|---|
| 1. Поля аудиту на трьох сутностях | `AuditableEntity` | `AuditMappingTest`, колонки в БД |
| 2. Користувач із `SecurityContext` | `CurrentAuditor`, `AuditorAware` | `CurrentAuditorTest`, `AuditingConfigTest` |
| 3. Немає користувача | явний `IllegalStateException` | `CurrentAuditorTest` |
| 4. Історія версій, автор, час, `@NotAudited` з поясненням | Envers, `AuditRevision`, `copies` | `AuditMappingTest`, розділ 3 |
| 5. ADMIN-ендпоінт історії | `HistoryController` | `HistoryControllerTest`, Postman 20-24 |
| 6. Chunk-імпорт, розмір із конфігурації | `CatalogImportJobConfig`, `catalog.import.chunk-size` | `ImportConfigDefaultsTest` |
| 7. Нові, оновлені, незмінені | `CatalogRowProcessor` | `CatalogRowProcessorTest`, Postman 02-08 |
| 8. Skip з лімітом і логом | `skipLimit`, `CatalogImportSkipListener` | `CatalogImportSkipListenerTest`, Postman 09-12 |
| 9. Власна особа імпорту | `CatalogImportJobListener` | `CatalogImportJobListenerTest`, історія в Postman 21 |
| 10. 202 + номер, статус із лічильниками | `CatalogImportController` | `CatalogImportControllerTest`, Postman 02-03 |
| 11. 409 на повторний файл, `rerun` | параметри `file`, `run.id` | `CatalogImportServiceTest`, Postman 04-05 |
| 12. Захист від path traversal | `ImportFileResolver` | `ImportFileResolverTest`, Postman 13-14 |
| 13. Схеми через Liquibase | `003`-`007`, `initialize-schema: never` | `ImportConfigDefaultsTest` |
| 14. Тригери БД (необов'язкове) | не виконувалось | - |

## 7. Запуск і перевірка

```
mvn clean verify
```

Підготовка: Postgres, Keycloak, RabbitMQ запущені. Створити каталог імпорту й скопіювати приклади:

```
mkdir -p ~/library-import
cp samples/import/*.csv ~/library-import/
```

Запустити `SchedulerApplication` і `LibraryApplication`, імпортувати в Postman `postman/Library.lab11.postman_collection.json` і виконати запити по порядку. Після кожного запиту на імпорт зачекати секунду й виконати наступний запит статусу.

Що очікувати:

| Файл | Очікування |
|---|---|
| `catalog-books.csv` | 10 нових книг, `write` 10 |
| той самий файл ще раз | 409; з `rerun: true` усі 10 відфільтровані, `write` 0 |
| `catalog-books-v2.csv` | 4 книги змінені, 2 нові, 6 відфільтрованих |
| `catalog-with-errors.csv` | 3 нові, 6 пропущених; у лозі номери рядків і причини |
| `catalog-too-many-errors.csv` | 25 поганих рядків перевищують ліміт 20, статус `FAILED` |

Налаштування через змінні оточення: `CATALOG_IMPORT_DIR`, `CATALOG_IMPORT_CHUNK_SIZE`, `CATALOG_IMPORT_SKIP_LIMIT`.

## 8. Обмеження та примітки

- Очікування за прикладами файлів у розділі 7 розраховані за вмістом файлів і логікою processor; фактичні числа з вашого запуску мають збігатися, а скріншоти їх підтвердять.
- Дублікат ISBN усередині одного файлу вважається помилкою другого рядка; перший рядок зберігається.
- Книги, створені до міграції, мають автора `migration`, а в `books_aud` для них немає початкової версії: історія ведеться від першої зміни після міграції.
- Статус запуску читається з таблиць Spring Batch, тож доступний і після перезапуску застосунку.
- Імпорт використовує окремий пул потоків (1-2 потоки), це не заважає виконавцям `@Async` з лаби 5.
