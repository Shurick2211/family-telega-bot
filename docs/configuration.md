# Конфигурация и запуск

Источник: `src/main/resources/application.yml`; значения из `.env` (`spring.config.import: optional:file:.env[.properties]`). `.env` в `.gitignore`.

## Переменные окружения

| Переменная | Обяз. | По умолчанию | Описание |
|---|---|---|---|
| `PORT` | нет | `9091` | HTTP-порт |
| `DB_HOST/DB_PORT/DB_NAME/DB_USERNAME/DB_PASSWORD` | нет | `localhost/5432/postgres/u0_a325/postgres` | PostgreSQL |
| `APP_TIMEZONE` | нет | `Europe/Kyiv` | Зона для крон-задач |
| `CLEAR_CONTEXT_CRON` | нет | `0 0 2 * * *` | Очистка контекста (старше 30 дней; личные чаты — старше 24 ч) |
| `DAILY_SUMMARY_CRON` | нет | `0 30 21 * * *` | Дневная сводка |
| `MONTHLY_SUMMARY_CRON` | нет | `0 45 21 * * *` | Месячная сводка |
| `TELEGRAM_BOT_USERNAME` / `TELEGRAM_BOT_TOKEN` | да | — | Бот |
| `TELEGRAM_BOT_API_BASE_URL` | да | — | Базовый URL Bot API |
| `NEWS_CHAT_ID` | да | — | Чат новостей: не отбрасываются сообщения при сбое загрузки, нет авто-расшифровки; личный диалог идёт как новости; контекст дня не режется по 3 часам; реакции игнорируются; алерт низкого заряда шлётся туда |
| `DOWNLOADER_ENDPOINT` | да | — | Сервис скачивания видео |
| `AUTO_TRANSCRIBE` | нет | `false` | Авто-расшифровка голоса/видео без команды в контекст (любые чаты, кроме `NEWS_CHAT_ID`) |
| `AI_API_BASE_URL` | да | — | Без завершающего `/`, иначе ломается POST |
| `AI_API_KEY` / `AI_API_KEY_2` | да | — | Основной и второй ключ |
| `ENABLE_SECONDARY` | нет | `false` | Второй ключ — основной для новостей |
| `AI_DEFAULT_MODEL` | да | — | Модель диалога |
| `AI_SYSTEM_PROMPT` | да | — | Системный промпт диалога |
| `TRANSCRIPTION_MODEL` | нет | `gemini-3.5-flash-lite` | Расшифровка |
| `TTS_MODEL` | нет | `gemini-3.1-flash-tts-preview` | Озвучка |
| `TTS_VOICE` | нет | `Puck` | Голос TTS |
| `OLLAMA_BASE_URL` | нет | `http://localhost:11434` | Ollama для ответов «лама» (Termux, тот же телефон) |
| `OLLAMA_MODEL` | нет | `bot-qwen` | Локальная модель для «лама» |
| `MQTT_ENABLED` | нет | `false` | Приём из MQTT и команда `/sensor` |
| `MQTT_URL` | нет | `tcp://localhost:1883` | Брокер |
| `MQTT_USERNAME` / `MQTT_PASSWORD` | нет | `mqtt` / `mqtt` | Учётка брокера |
| `MQTT_TOPICS` | нет | `temp-hum/temperature`, `temp-hum/humidity`, `temp-hum/room/{temperature,humidity,pressure}` | Топики через запятую; `/sensor` и `/hello` читают именно эти пять |

`AiChatProperties.isConfigured()` = заданы base-url, ключ, модель (и второй ключ, если `ENABLE_SECONDARY`).

## Запуск

- **Локально:** `./gradlew bootRun` (нужен PostgreSQL).
- **Docker:** `docker-compose.yml` — `app`, `db` (postgres:15), `video-downloader`. `docker-compose.prod.yml` — продовый вариант.
- **Termux (прод):** `service.sh` (runit, wake-lock) → `start.sh`. Root и Docker недоступны; ffmpeg ищется `TermuxFFMPEGLocator`.
- **CI/CD:** `.github/workflows/build.yml` собирает и пушит образ в ghcr.io, `deploy.yml` по SSH делает `docker compose pull && up -d`.

## Миграции БД

`db/changelog/db.changelog-master.yml` → `changes/01…03-*.sql`. Новый файл — следующий номер, подключить в master. Hibernate: `ddl-auto: validate`.

## Локализация

`messages.properties` (дефолт) + `_en`, `_uk`, `_ru`, `_sk`. Новый ключ добавляется во все пять.
