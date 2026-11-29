# Explore With Me (Spring Cloud)

Приложение разбито на модули и запускается как набор микросервисов под управлением Eureka,
с централизованной конфигурацией (Spring Cloud Config) и единой точкой входа (Spring Cloud Gateway).
Межсервисное взаимодействие построено на OpenFeign с защитой вызовов через Resilience4j
(CircuitBreaker + fallback).

## Структура проекта

```
infra/
  discovery-server   — Eureka Server (реестр сервисов), фиксированный порт 8761
  config-server      — Spring Cloud Config Server (native-профиль), случайный порт
  gateway-server     — Spring Cloud Gateway, фиксированный порт 8080 (единая точка входа)
core/
  ewm-common         — общие DTO, исключения и GlobalExceptionHandler
  user-service       — пользователи, случайный порт
  event-service      — события, случайный порт
  request-service    — заявки на участие, случайный порт
  additional-service — категории, подборки, оценки, случайный порт
stats/
  stats-dto          — DTO сервиса статистики
  stats-client       — HTTP-клиент и автоконфигурация для event-service
  stats-server       — сервис статистики, случайный порт
```

Сервисные имена (service-id) в Eureka: `discovery-server`, `config-server`, `gateway-server`,
`user-service`, `event-service`, `request-service`, `additional-service`, `stats-server`.

## Как это работает

1. `discovery-server` поднимается первым — он не регистрируется сам в себе.
2. `config-server` регистрируется в Eureka и раздаёт конфигурацию из
   `infra/config-server/src/main/resources/config/<service-id>.properties`.
3. Остальные сервисы при старте указывают `spring.config.import=configserver:` и
   `spring.cloud.config.discovery.enabled=true`, поэтому адрес config-server находят через Eureka
   (жёстко зашитый хост не нужен).
4. `gateway-server` маршрутизирует запросы по `lb://<service-id>` (см. таблицу маршрутов ниже).
   Дополнительно включён `discovery.locator`, поэтому каждый сервис доступен по своему service-id
   (например, `/stats-server/...`).

### Кто с кем общается

| Сервис             | Внешние зависимости                                                                   |
|--------------------|---------------------------------------------------------------------------------------|
| user-service       | нет                                                                                   |
| event-service      | `additional-service` (категории, оценки), `request-service` (заявки), `stats-server`   |
| request-service    | `event-service` (валидация события), `user-service` (валидация пользователя)           |
| additional-service | `event-service` (события для подборок и проверка категории), `user-service` (участники) |

Внутренние эндпоинты (их вызывают только Feign-клиенты сервисов):

| Эндпоинт                                                          | Сервис             | Назначение                     |
|-------------------------------------------------------------------|--------------------|--------------------------------|
| `GET /internal/users/{id}`, `GET /internal/users?ids=`            | user-service       | сведения о пользователе(ях)    |
| `GET /internal/events/{id}`                                       | event-service      | полные данные события          |
| `GET /internal/events/short?ids=`, `/published?ids=`              | event-service      | краткие данные событий         |
| `GET /internal/events/exists?categoryId=`                         | event-service      | есть ли события в категории    |
| `GET /internal/requests/count?eventIds=`                          | request-service    | число подтверждённых заявок    |
| `GET /internal/requests/event/{eventId}`                          | request-service    | заявки события                 |
| `PATCH /internal/requests/status`                                 | request-service    | смена статусов заявок          |
| `GET /internal/categories/{id}`, `GET /internal/categories?ids=`  | additional-service | категории                      |
| `GET /internal/ratings?eventIds=`, `/internal/ratings/{eventId}`  | additional-service | суммы оценок событий           |

Feign-клиенты используют CircuitBreaker `remoteServices`: при недоступности сервиса возвращается
безопасное значение (пустой список, `false`, `null`), поэтому деградация одного сервиса не роняет
остальные. Ответы 404/400/409 удалённого сервиса пробрасываются клиенту как есть (исключены из
подсчёта ошибок через `ignore-exceptions`), а сетевые сбои превращаются в 503. Для вызовов
статистики в `event-service` дополнительно настроены CircuitBreaker и Retry с именем `stats`.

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

| Сервис             | Порт                         |
|--------------------|------------------------------|
| discovery-server   | 8761 (фиксированный)         |
| gateway-server     | 8080 (фиксированный)         |
| config-server      | случайный (`SERVER_PORT:0`)  |
| user-service       | случайный (`SERVER_PORT:0`)  |
| event-service      | случайный (`SERVER_PORT:0`)  |
| request-service    | случайный (`SERVER_PORT:0`)  |
| additional-service | случайный (`SERVER_PORT:0`)  |
| stats-server       | случайный (`SERVER_PORT:0`)  |

Все порты переопределяются переменной окружения `SERVER_PORT`.
Адрес Eureka — переменной `EUREKA_URL` (по умолчанию `http://localhost:8761/eureka/`).

### Маршруты gateway

Специфичные маршруты имеют меньший `order` и проверяются раньше общих префиксов.

| Путь                                                                | order | Сервис             |
|---------------------------------------------------------------------|-------|--------------------|
| `/users/*/requests`, `/users/*/requests/**`                         | 5     | request-service    |
| `/user/*/event/*/like`, `/user/*/event/*/dislike`                   | 5     | additional-service |
| `/users/*/events`, `/users/*/events/**`                             | 5     | event-service      |
| `/admin/users`, `/admin/users/**`                                   | 10    | user-service       |
| `/admin/events/**`                                                  | 10    | event-service      |
| `/admin/categories/**`                                              | 10    | additional-service |
| `/admin/compilations/**`                                            | 10    | additional-service |
| `/users`, `/users/**`                                               | 100   | user-service       |
| `/events`, `/events/**`                                             | 100   | event-service      |
| `/categories/**`                                                    | 100   | additional-service |
| `/compilations/**`                                                  | 100   | additional-service |
| `/hit`, `/stats`, `/stats/**`                                       | 100   | stats-server       |

Запросы заявок конкретного события (`GET|PATCH /users/{userId}/events/{eventId}/requests`)
обслуживает `event-service`: он проверяет владельца события и делегирует работу в `request-service`.

## Запуск

Docker используется **только для баз данных**, сервисы запускаются локально из собранных jar-файлов.

`docker-compose.yml` поднимает два контейнера PostgreSQL (пользователь `postgres`, пароль `password`):

| Контейнер  | Базы данных                                                          | Порт на хосте |
|------------|----------------------------------------------------------------------|---------------|
| `ewm-db`   | `ewm_user_db`, `ewm_event_db`, `ewm_request_db`, `ewm_additional_db` | 5432          |
| `stats-db` | `ewm_stats_db`                                                       | 5433          |

Базы микросервисов создаются скриптом `docker/init-databases.sql`, который монтируется в
`docker-entrypoint-initdb.d` контейнера `ewm-db` и выполняется при первой инициализации данных.
Схемы таблиц каждый сервис создаёт сам (`spring.sql.init.mode=always` + `classpath:schema.sql`).

> Данные PostgreSQL хранятся в контейнере `ewm-db`. Если контейнер остался от предыдущей версии
> проекта (там была только одна база), пересоздайте его: `docker compose down -v`.

```bash
# 1. Собрать jar-файлы
mvn clean package -DskipTests

# 2. Поднять базы данных и дождаться статуса healthy
docker compose up -d --wait

# 3. Запустить сервисы (каждый в своём терминале)
java -jar infra/discovery-server/target/discovery-server-0.0.1-SNAPSHOT.jar
java -jar infra/config-server/target/config-server-0.0.1-SNAPSHOT.jar
java -jar stats/stats-server/target/stats-server-0.0.1-SNAPSHOT.jar
java -jar core/user-service/target/user-service-0.0.1-SNAPSHOT.jar
java -jar core/event-service/target/event-service-0.0.1-SNAPSHOT.jar
java -jar core/request-service/target/request-service-0.0.1-SNAPSHOT.jar
java -jar core/additional-service/target/additional-service-0.0.1-SNAPSHOT.jar
java -jar infra/gateway-server/target/gateway-server-0.0.1-SNAPSHOT.jar
```

Каждый сервис подключается к своей базе:

| Сервис             | JDBC URL                                             |
|--------------------|------------------------------------------------------|
| user-service       | `jdbc:postgresql://localhost:5432/ewm_user_db`        |
| event-service      | `jdbc:postgresql://localhost:5432/ewm_event_db`       |
| request-service    | `jdbc:postgresql://localhost:5432/ewm_request_db`     |
| additional-service | `jdbc:postgresql://localhost:5432/ewm_additional_db`  |
| stats-server       | `jdbc:postgresql://localhost:5433/ewm_stats_db`       |

Проверка:

```bash
curl http://localhost:8761/eureka/apps        # список зарегистрированных сервисов
curl http://localhost:8761/eureka/apps        # список сервисов и их фактических портов
curl http://localhost:8080/categories         # запрос через gateway
curl -X POST http://localhost:8080/hit -H 'Content-Type: application/json' \
     -d '{"app":"ewm-main-service","uri":"/events","ip":"127.0.0.1","timestamp":"2024-06-15 12:00:00"}'
curl 'http://localhost:8080/stats?start=2000-01-01%2000:00:00&end=2100-01-01%2000:00:00'
```

Формат `timestamp` в теле запроса `/hit` — `yyyy-MM-dd HH:mm:ss`.

Остановка баз данных:

```bash
docker compose down
```

### Если порт 5432 уже занят

Если на машине работает локальный PostgreSQL, опубликуйте порт контейнера `ewm-db` на 5434 через
локальный overlay-файл `docker-compose.local.yml` (он не коммитится в git):

```yaml
services:
  ewm-db:
    ports: !override
      - "5434:5432"
```

```bash
docker compose -f docker-compose.yml -f docker-compose.local.yml up -d --wait
java -jar core/user-service/target/user-service-0.0.1-SNAPSHOT.jar \
     --spring.datasource.url=jdbc:postgresql://localhost:5434/ewm_user_db
# аналогично для event-service, request-service и additional-service (каждый со своей базой в URL)
```

Без этого флага сервисы ищут базы на `localhost:5432`, то есть на вашем локальном PostgreSQL.
Тег `!override` требует Docker Compose 2.24+.

## Тесты

```bash
mvn test
```

Тестовые профили отключают config-server и Eureka (`spring.cloud.config.enabled=false`,
`eureka.client.enabled=false`), а Feign-клиенты в unit-тестах мокаются.

## Спецификации

- `ewm-main-service-spec.json` — API, публикуемое через gateway (порт 8080)
- `ewm-stats-service-spec.json` — API сервиса статистики
- `postman/feature.json` — коллекция Postman (baseUrl `http://localhost:8080`)

