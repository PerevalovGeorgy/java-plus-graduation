-- Инициализация баз данных микросервисов EWM.
-- Скрипт выполняется один раз при создании контейнера ewm-db (docker-entrypoint-initdb.d).
CREATE DATABASE ewm_user_db;
CREATE DATABASE ewm_event_db;
CREATE DATABASE ewm_request_db;
CREATE DATABASE ewm_additional_db;
