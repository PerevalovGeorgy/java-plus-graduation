# syntax=docker/dockerfile:1

# Универсальный Dockerfile для любого модуля проекта.
# Модуль передаётся аргументом сборки, например:
#   docker build --build-arg MODULE=core/event-service -t ewm/event-service .
# Именно так его использует docker-compose.yml.
ARG MAVEN_IMAGE=maven:3.9-eclipse-temurin-21
ARG RUNTIME_IMAGE=eclipse-temurin:21-jre-alpine

FROM ${MAVEN_IMAGE} AS build
ARG MODULE

WORKDIR /workspace

# Копируем весь проект: Maven сам соберёт нужный модуль и его зависимости из reactor-а.
COPY . .

# Кеш локального репозитория переиспользуется между сборками всех сервисов,
# поэтому зависимости скачиваются один раз.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -DskipTests -pl "${MODULE}" -am package \
    && mkdir -p /dist \
    && cp "${MODULE}"/target/*.jar /dist/app.jar

FROM ${RUNTIME_IMAGE}
ARG MODULE

LABEL org.opencontainers.image.title="ewm ${MODULE}"

# Приложение работает не от root.
RUN addgroup -S ewm && adduser -S ewm -G ewm

WORKDIR /app
COPY --from=build /dist/app.jar /app/app.jar
RUN chown -R ewm:ewm /app

USER ewm

# JVM корректно живёт в контейнере с ограничением памяти.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
