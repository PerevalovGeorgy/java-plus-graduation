# Explore With Me (Spring Cloud)

Приложение разбито на модули и запускается как набор микросервисов под управлением Eureka,
с централизованной конфигурацией (Spring Cloud Config) и единой точкой входа (Spring Cloud Gateway).
Межсервисное взаимодействие построено на OpenFeign с защитой вызовов через Resilience4j
(CircuitBreaker + fallback).

## Структура проекта

```
infra/
  discovery-server    — Eureka Server (реестр сервисов), фиксированный порт 8761
  config-server       — Spring Cloud Config Server (native-профиль), случайный порт
  gateway-server      — Spring Cloud Gateway, фиксированный порт 8080 (единая точка входа)
core/
  ewm-common          — общие DTO, исключения и GlobalExceptionHandler
  user-service        — пользователи, случайный порт
  event-service       — события, случайный порт
  request-service     — заявки на участие, случайный порт
  compilation-service — категории, подборки, оценки, случайный порт
stats/
  serialization        — Avro-схемы и сериализаторы для Kafka
  stats-client         — gRPC-клиенты коллектора и анализатора (автоконфигурация)
  collector            — gRPC-сервер, принимает действия пользователей и пишет их в Kafka
  aggregator           — считает коэффициенты сходства событий по действиям пользователей
  analyzer             — хранит агрегаты в своей БД и отдаёт рекомендации по gRPC
```

Рекомендательная подсистема работает по схеме «collector → Kafka → aggregator → Kafka → analyzer»:
core-сервисы вызывают только collector (запись действий) и analyzer (чтение рекомендаций и
коэффициентов сходства), а обмен между собой сервисы статистики ведут через Kafka.

Сервисные имена (service-id) в Eureka: `discovery-server`, `config-server`, `gateway-server`,
`user-service`, `event-service`, `request-service`, `compilation-service`,
`collector`, `aggregator`, `analyzer`.

## Как это работает

1. `discovery-server` поднимается первым — он не регистрируется сам в себе.
2. `config-server` регистрируется в Eureka и раздаёт конфигурацию из
   `infra/config-server/src/main/resources/config/<service-id>.properties`.
3. Остальные сервисы при старте указывают `spring.config.import=configserver:` и
   `spring.cloud.config.discovery.enabled=true`, поэтому адрес config-server находят через Eureka
   (жёстко зашитый хост не нужен).
4. `gateway-server` маршрутизирует запросы по `lb://<service-id>` (см. таблицу маршрутов ниже).
   Дополнительно включён `discovery.locator`, поэтому каждый сервис доступен по своему service-id
   (например, `/user-service/internal/users/1`).

### Кто с кем общается

| Сервис              | Внешние зависимости                                                                                  |
|---------------------|------------------------------------------------------------------------------------------------------|
| user-service        | нет                                                                                                  |
| event-service       | `compilation-service` (категории, оценки), `request-service` (заявки), `collector` (просмотры), `analyzer` (рекомендации, сходство) |
| request-service     | `event-service` (валидация события), `user-service` (валидация пользователя), `collector` (регистрации) |
| compilation-service | `event-service` (события для подборок и проверка категории), `user-service` (участники), `collector` (лайки) |

Внутренние эндпоинты (их вызывают только Feign-клиенты сервисов):

| Эндпоинт                                                         | Сервис              | Назначение                  |
|------------------------------------------------------------------|---------------------|-----------------------------|
| `GET /internal/users/{id}`, `GET /internal/users?ids=`           | user-service        | сведения о пользователе(ях) |
| `GET /internal/events/{id}`                                      | event-service       | полные данные события       |
| `GET /internal/events/short?ids=`, `/published?ids=`             | event-service       | краткие данные событий      |
| `GET /internal/events/exists?categoryId=`                        | event-service       | есть ли события в категории |
| `GET /internal/requests/count?eventIds=`                         | request-service     | число подтверждённых заявок |
| `GET /internal/requests/event/{eventId}`                         | request-service     | заявки события              |
| `PATCH /internal/requests/status`                                | request-service     | смена статусов заявок       |
| `GET /internal/categories/{id}`, `GET /internal/categories?ids=` | compilation-service | категории                   |
| `GET /internal/ratings?eventIds=`, `/internal/ratings/{eventId}` | compilation-service | суммы оценок событий        |

Feign-клиенты используют CircuitBreaker `remoteServices`: при недоступности сервиса возвращается
безопасное значение (пустой список, `false`, `null`), поэтому деградация одного сервиса не роняет
остальные. Ответы 404/400/409 удалённого сервиса пробрасываются клиенту как есть (исключены из
подсчёта ошибок через `ignore-exceptions`), а сетевые сбои превращаются в 503. Для вызовов
Вызовы рекомендательной подсистемы идут не по HTTP, а по gRPC (клиенты из `stats/stats-client`),
поэтому CircuitBreaker с именем `stats` навешан на тонкие обёртки `StatsGateway` в
`event-service`, `request-service` и `compilation-service`: при недоступности коллектора или
анализатора действие просто не записывается, а бизнес-операция завершается успешно.

Ответы удалённых сервисов в доменные исключения переводит единственный компонент —
`ApiErrorDecoder`; `RemoteCalls` оставлен только как страховка от транспортных сбоев Feign.
Таймауты Feign ограничены (`connect-timeout=1000`, `read-timeout=3000`), потому что обогащение
события делает несколько последовательных удалённых вызовов.

Feign-клиенты и их конфигурация (`ru.practicum.gateway.client`) объявлены в каждом сервисе
отдельно: в JVM конкретного сервиса попадает только нужный набор клиентов, поэтому одинаковые
имена классов в разных модулях не конфликтуют. В качестве HTTP-клиента используется Apache
HttpClient 5 (`feign-hc5`): стандартный `HttpURLConnection` не поддерживает метод PATCH,
которым event-service меняет статусы заявок.


## Порты

Приложения слушают случайный порт: в конфигурации стоит `server.port=${SERVER_PORT:0}`,
операционная система выдаёт свободный порт, и сервис регистрируется в Eureka именно с ним.
Поэтому ни gateway, ни Feign-клиенты не знают портов заранее — они разрешают адрес по service-id.
Фиксированные порты остались только там, где адрес нужен до обращения к Eureka:

| Сервис              | Порт приложения                    | Порт actuator (`MANAGEMENT_PORT`) |
|---------------------|------------------------------------|-----------------------------------|
| discovery-server    | 8761 (фиксированный, `EUREKA_URL`) | 8761                              |
| gateway-server      | 8080 (фиксированный, точка входа)  | 8080                              |
| config-server       | случайный (`SERVER_PORT=0`)        | 8079                              |
| user-service        | случайный (`SERVER_PORT=0`)        | 8091                              |
| event-service       | случайный (`SERVER_PORT=0`)        | 8092                              |
| request-service     | случайный (`SERVER_PORT=0`)        | 8093                              |
| compilation-service | случайный (`SERVER_PORT=0`)        | 8094                              |
| collector           | случайный (`SERVER_PORT=0`) и для gRPC | 8095                              |
| aggregator          | случайный (`SERVER_PORT=0`)        | 8096                              |
| analyzer            | случайный (`SERVER_PORT=0`) и для gRPC | 8097                              |

Порты gRPC-серверов тоже выдаёт ОС (`grpc.server.port=0`). Фактический порт сервер публикует
в метаданные инстанса Eureka (`gRPC.port`), а core-сервисы находят коллектор и анализатор по именам
`discovery:///collector` и `discovery:///analyzer`: gRPC-клиент резолвит адрес через Eureka
и берёт порт из этих метаданных.

Порт приложения переопределяется переменной `SERVER_PORT`, адрес Eureka — переменной `EUREKA_URL`
(по умолчанию `http://localhost:8761/eureka/`).

Actuator вынесен на отдельный фиксированный management-порт (`management.server.port`), потому что
`healthcheck` не может угадать случайный порт приложения. Значения по умолчанию у сервисов разные,
поэтому локальный запуск нескольких приложений из IDE тоже не конфликтует, а внутри compose у каждого
контейнера свой сетевой namespace. Так как порт приложения заранее неизвестен, на хост публикуются
только gateway (8080), Eureka (8761) и базы данных.

### Маршруты gateway

Специфичные маршруты имеют меньший `order` и проверяются раньше общих префиксов.

| Путь                                              | order | Сервис              |
|---------------------------------------------------|-------|---------------------|
| `/users/*/requests`, `/users/*/requests/**`       | 5     | request-service     |
| `/user/*/event/*/like`, `/user/*/event/*/dislike` | 5     | compilation-service |
| `/users/*/events`, `/users/*/events/**`           | 5     | event-service       |
| `/admin/users`, `/admin/users/**`                 | 10    | user-service        |
| `/admin/events/**`                                | 10    | event-service       |
| `/admin/categories/**`                            | 10    | compilation-service |
| `/admin/compilations/**`                          | 10    | compilation-service |
| `/users`, `/users/**`                             | 100   | user-service        |
| `/events`, `/events/**`                           | 100   | event-service       |
| `/categories/**`                                  | 100   | compilation-service |
| `/compilations/**`                                | 100   | compilation-service |

Запросы заявок конкретного события (`GET|PATCH /users/{userId}/events/{eventId}/requests`)
обслуживает `event-service`: он проверяет владельца события и делегирует работу в `request-service`.

## Запуск

Весь проект (инфраструктура, сервисы и базы данных) поднимается одной командой — локально
установленный JDK/Maven не нужен, достаточно Docker с BuildKit:

```bash
docker compose up -d --build --wait
```

Сборку образов выполняет multi-stage `Dockerfile` в корне проекта: в builder-стадии Maven
собирает нужный модуль (`MODULE` — аргумент сборки), в runtime-стадию копируется только
исполняемый jar. Один и тот же файл используется для всех сервисов:

```bash
docker build --build-arg MODULE=core/event-service -t ewm/event-service .
```

`docker-compose.yml` описывает все контейнеры (пользователь `postgres`, пароль `password`).
Порт приложения у бизнес-сервисов случайный, поэтому на хост он не публикуется — снаружи
сервисы доступны только через gateway; `healthcheck` обращается к actuator на management-порту:

| Контейнер             | Назначение                                                         | Порт приложения | Actuator | На хосте |
|-----------------------|--------------------------------------------------------------------|-----------------|----------|----------|
| `discovery-server`    | Eureka (реестр сервисов)                                           | 8761            | 8761     | 8761     |
| `config-server`       | Spring Cloud Config Server                                         | случайный       | 8079     | —        |
| `gateway-server`      | единая точка входа                                                 | 8080            | 8080     | 8080     |
| `user-service`        | пользователи                                                       | случайный       | 8091     | —        |
| `event-service`       | события                                                            | случайный       | 8092     | —        |
| `request-service`     | заявки на участие                                                  | случайный       | 8093     | —        |
| `compilation-service` | категории, подборки, оценки                                        | случайный       | 8094     | —        |
| `collector`           | действия пользователей (просмотры, регистрации, лайки)              | случайный       | 8095     | —        |
| `aggregator`          | коэффициенты сходства событий                                       | случайный       | 8096     | —        |
| `analyzer`            | рекомендации и сходство событий (gRPC + БД)                          | случайный       | 8097     | —        |
| `kafka`               | брокер сообщений рекомендательной подсистемы                        | 9092            | —        | 9092     |
| `ewm-db`              | `ewm_user_db`, `ewm_event_db`, `ewm_request_db`, `ewm_compilation` | 5432            | —        | 5432     |
| `stats-db`            | `ewm_stats_db`                                                     | 5432            | —        | 5433     |

Порядок запуска обеспечивают `healthcheck` и `depends_on: condition: service_healthy`:
`discovery-server` → `config-server` → остальные сервисы (каждый дополнительно ждёт свою БД,
а `collector`, `aggregator` и `analyzer` — ещё и `kafka`).
`gateway-server` ждёт только discovery- и config-server, поэтому стартует параллельно с бизнес-сервисами
и начинает проксировать запросы, как только те зарегистрируются в Eureka.
Core-сервисы от рекомендательной подсистемы не зависят: вызовы идут через CircuitBreaker `stats`,
и при недоступном коллекторе или анализаторе действие просто пропускается.
Внутри контейнеров `SERVER_PORT=0`: порт выдаёт ОС, сервис регистрирует в Eureka именно его,
а `healthcheck` проверяет `/actuator/health` на фиксированном management-порту (`MANAGEMENT_PORT`).

Базы микросервисов создаются скриптом `docker/init-databases.sql`, который монтируется в
`docker-entrypoint-initdb.d` контейнера `ewm-db` и выполняется при первой инициализации данных.
Схемы таблиц каждый сервис создаёт сам (`spring.sql.init.mode=always` + `classpath:schema.sql`).

> Данные PostgreSQL хранятся в именованных томах `ewm-db-data` и `stats-db-data`.
> Удалить данные и пересоздать базы: `docker compose down -v`.

Внутри сети compose сервисы обращаются к базам по именам контейнеров — эти адреса передаются
в переменной `SPRING_DATASOURCE_URL`:

| Сервис              | JDBC URL                                           |
|---------------------|----------------------------------------------------|
| user-service        | `jdbc:postgresql://ewm-db:5432/ewm_user_db`        |
| event-service       | `jdbc:postgresql://ewm-db:5432/ewm_event_db`       |
| request-service     | `jdbc:postgresql://ewm-db:5432/ewm_request_db`     |
| compilation-service | `jdbc:postgresql://ewm-db:5432/ewm_compilation`    |
| analyzer            | `jdbc:postgresql://stats-db:5432/ewm_stats_db`     |

Проверка:

```bash
docker compose ps                             # все контейнеры в статусе healthy
curl http://localhost:8761/eureka/apps        # сервисы и их реальные (случайные) порты
curl http://localhost:8080/categories         # запрос через gateway

# рекомендации пользователю и похожие события — event-service ходит в анализатор по gRPC
curl 'http://localhost:8080/events/recommendations?userId=1&maxResults=10'
curl 'http://localhost:8080/events/1/similar?userId=1&maxResults=10'

# health внутреннего сервиса: порт приложения неизвестен, а management-порт фиксирован
docker compose exec event-service wget -qO- http://127.0.0.1:8092/actuator/health
docker compose exec collector wget -qO- http://127.0.0.1:8095/actuator/health
docker compose exec analyzer wget -qO- http://127.0.0.1:8097/actuator/health
```

Просмотры, регистрации и лайки core-сервисы отправляют в коллектор по gRPC, поэтому отдельные
HTTP-эндпоинты статистики (`/hit`, `/stats`) больше не публикуются: действия возникают как
побочный эффект бизнес-операций (`GET /events/{id}`, подтверждение заявки, лайк события).

Полезные команды:

```bash
docker compose logs -f event-service   # логи одного сервиса
docker compose up -d --build           # пересобрать образы после изменений кода
docker compose down                    # остановить всё (данные в томах сохраняются)
docker compose down -v                 # остановить и удалить данные БД
```

### Локальный запуск сервисов без Docker

Если сервисы нужно запускать из IDE, поднимите только базы, а приложения собирайте локально:

```bash
# базы данных и брокер рекомендательной подсистемы
docker compose up -d --wait ewm-db stats-db kafka
mvn clean package -DskipTests

java -jar infra/discovery-server/target/discovery-server-0.0.1-SNAPSHOT.jar
java -jar infra/config-server/target/config-server-0.0.1-SNAPSHOT.jar
java -jar stats/collector/target/collector-0.0.1-SNAPSHOT.jar
java -jar stats/aggregator/target/aggregator-0.0.1-SNAPSHOT.jar
java -jar stats/analyzer/target/analyzer-0.0.1-SNAPSHOT.jar
java -jar core/user-service/target/user-service-0.0.1-SNAPSHOT.jar
java -jar core/event-service/target/event-service-0.0.1-SNAPSHOT.jar
java -jar core/request-service/target/request-service-0.0.1-SNAPSHOT.jar
java -jar core/compilation-service/target/compilation-service-0.0.1-SNAPSHOT.jar
java -jar infra/gateway-server/target/gateway-server-0.0.1-SNAPSHOT.jar
```

В этом режиме используются значения по умолчанию из config-server: `jdbc:postgresql://localhost:5432/...`
для основных сервисов и `jdbc:postgresql://localhost:5433/ewm_stats_db` для анализатора,
Kafka — `localhost:9092`.

Порты приложений локально случайные (фиксированы только `gateway-server` — 8080 и Eureka — 8761:
gRPC-порты коллектора и анализатора тоже выдаёт ОС), а actuator отвечает на management-порту:
config-server — 8079, user-service — 8091, event-service — 8092, request-service — 8093,
compilation-service — 8094, collector — 8095, aggregator — 8096, analyzer — 8097.
Если management-порт занят другим процессом, переопределите его переменной `MANAGEMENT_PORT`:

```bash
MANAGEMENT_PORT=9192 java -jar core/event-service/target/event-service-0.0.1-SNAPSHOT.jar
```

Порт, который приложение получило от ОС, видно в логах (`Tomcat started on port ...`) и в Eureka.

### Если порт 5432 уже занят

Если на машине работает локальный PostgreSQL, опубликуйте порт контейнера `ewm-db` на 5434 через
локальный overlay-файл `docker-compose.local.yml`:

```yaml
services:
  ewm-db:
    ports: !override
      - "5434:5432"
```

```bash
docker compose -f docker-compose.yml -f docker-compose.local.yml up -d --build --wait
```

Overlay меняет только публикацию порта на хосте: контейнеры общаются по внутренней сети compose,
поэтому сервисам ничего перенастраивать не нужно. При локальном запуске без Docker (см. раздел
выше) передайте адрес явно:

```bash
java -jar core/user-service/target/user-service-0.0.1-SNAPSHOT.jar \
     --spring.datasource.url=jdbc:postgresql://localhost:5434/ewm_user_db
# аналогично для event-service, request-service и compilation-service (каждый со своей базой в URL)
```

Тег `!override` требует Docker Compose 2.24+.

## Тесты

```bash
mvn test
```

Тестовые профили отключают config-server и Eureka (`spring.cloud.config.enabled=false`,
`eureka.client.enabled=false`), а Feign-клиенты в unit-тестах мокаются.

## Спецификации

- `ewm-main-service-spec.json` — API, публикуемое через gateway (порт 8080)
- `ewm-stats-service-spec.json` — спецификация HTTP-сервиса статистики первого этапа: в финальной
  версии его заменила рекомендательная подсистема (collector + aggregator + analyzer, обмен по gRPC и Kafka)
- `postman/feature.json` — коллекция Postman (baseUrl `http://localhost:8080`)

