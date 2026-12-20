# CLAUDE.md — Family Telegram Bot

Spring Boot 3.5 / Java 17 / Gradle (Kotlin DSL). Self-hosted AI-бот для семейных чатов. Прод живёт на телефоне в Termux (без root и Docker), локально и на сервере — через `docker-compose`. Подробности — в `docs/`.

## Команды

```bash
./gradlew compileJava compileTestJava -q   # быстрая проверка компиляции
./gradlew test                             # тесты (JUnit 5, Mockito)
./gradlew bootRun                          # запуск; конфиг читается из .env
docker compose up -d                       # app + postgres + video-downloader
```

`.env` — секреты (токены, ключи AI). **Не коммитить, не читать значения, не выводить в чат.**

## Карта проекта (`src/main/java/org/nimko/com`)

| Пакет | Назначение |
|---|---|
| `bot/` | Ядро, не зависящее от мессенджера: `FamilyBot` (диспетчер), `BotSenderService`, `bot/messenger/*` (абстракции `IncomingMessage`, `ReactionEvent`, `MessengerUser`, `MediaFileService`) |
| `bot/commands/` | Одна команда = один `@Service`, реализующий `CommandProcess` |
| `impl_bot/telegram/` | Реализация под Telegram (long polling, отправка, скачивание файлов). Только здесь допустимы типы `org.telegram.*` |
| `ai/` | `AiChatService` (OpenAI-совместимый chat completions), `GeminiModelFallback`, `AiChatServiceAudioBook` (TTS) |
| `services/` | Бизнес-логика: перевод документов, docx, аудио (ffmpeg), i18n, расписание, Termux, загрузка медиа |
| `api/` | REST-контроллеры; отдают статические HTML-страницы |
| `entity/`, `repository/` | JPA; схема только через Liquibase (`ddl-auto: validate`) |
| `util/` | `BotUtils` (промпты, URL, локаль), `TranscribedUtils`, `ReadResourceUtils` |
| `config/` | `AppConfig` (бины AI), `AiChatProperties` |

Ресурсы: `prompts/*.txt` (системные промпты), `messages*.properties` (i18n: en/uk/ru/sk + дефолт), `static/*.html`, `db/changelog/`.

## Архитектурные правила

1. **Ядро не знает про Telegram.** Новая логика работает с `IncomingMessage` / `BotSenderService`, а не с `Update`/`Message` из SDK.
2. **Команда = `CommandProcess`**: `isCommand(String)` + `execute(...)` → `ReplyData` или `null` (если ответ уже отправлен асинхронно через `BotSenderService`). Диспетчер берёт **первую** подходящую по `@Order`. `UnknownCommand` (`@Order(10000)`) ловит любой `/…`, `DefaultMessage` — текст без `/`.
3. **Тяжёлая работа — асинхронно** (`CompletableFuture.runAsync`) с отправкой результата через `BotSenderService`; из `execute` вернуть `null`.
4. **Все тексты для пользователя — через `I18nService.getTranslate(key)`** и ключи во **всех пяти** `messages*.properties`. Не хардкодить строки в Java.
5. **Системные промпты — в `src/main/resources/prompts/`**, читаются через `BotUtils.xxxPrompt()`. Не вставлять длинные промпты в Java-код.
6. **AI-вызовы — только через `AiChatService`** (fallback моделей и второй ключ уже там). Прямых `RestClient` к провайдеру в командах быть не должно.
7. **Изменения БД — только новым Liquibase-файлом** `db/changelog/changes/NN-*.sql` + запись в `db.changelog-master.yml`. Старые changeSet не править.
8. **Конфиг — через `application.yml` + `.env`**, новые переменные добавлять с дефолтом, где это разумно, и описывать в `docs/configuration.md`.
9. **Совместимость с Termux:** никаких Docker/root-зависимостей в рантайме бота; ffmpeg ищется через `TermuxFFMPEGLocator`.

## Стиль кода

- Java 17, отступ 2 пробела, строка ≤ 100 символов (Google Java Style).
- Параметры и локальные переменные — `final`.
- Lombok (`@Slf4j`, `@RequiredArgsConstructor`) допустим; в старом коде встречается явный `LoggerFactory`.
- Логи на английском; тексты пользователю — через i18n.
- Тесты рядом, в `src/test/java` с тем же пакетом; новую нетривиальную логику (парсинг, fallback, чанкинг) покрывать тестом.

## Чек-лист перед завершением задачи

- [ ] `./gradlew compileJava compileTestJava -q` проходит
- [ ] `./gradlew test` проходит (или явно сказано, что не запускался)
- [ ] Новая команда: добавлена в `bot.help` во всех `messages*.properties` и в `docs/commands.md`
- [ ] Новая страница/сервис/настройка отражены в соответствующем файле `docs/`
- [ ] Секреты и `.env` не затронуты

## Spec-driven development

Изменения поведения (команда, AI-логика, страница, расписание, миграция) идут через спеку: `docs/development/README.md`.
1. Создай `docs/development/specs/NNN-<slug>/spec.md` (шаблон в `templates/`), получи согласование пользователя (`approved`).
2. Напиши `plan.md` с задачами, затем реализуй по задачам.
3. Закрой критерии приёмки, обнови `docs/`, `specs/INDEX.md` и `docs/development/roadmap.md` (журнал сделанного и запланированного), поставь статус `done`.

Используй навык `spec-driven`. Код без согласованной спеки не писать (кроме мелких правок: опечатки, тексты, зависимости). Отклонение от спеки — сначала правка спеки.

## Документация и навыки

- `docs/` — описание возможностей, сервисов, AI, конфигурации, веб-страниц. Обновляй вместе с кодом.
- `.claude/skills/`:
  - `add-html-page` — добавить HTML-страницу и метод в `HelloController`
  - `edit-ai-services` — менять AI-сервисы, модели, промпты, fallback
  - `edit-bot-logic` — добавлять/менять команды и логику бота
  - `deploy-termux` — собрать jar, скопировать jar и `.env` на телефон и перезапустить сервисы в Termux
  - `termux-logs-fix` — прочитать логи всех сервисов на телефоне, найти и исправить ошибки
  - `spec-driven` — вести новую функцию через спеку → план → реализацию → приёмку (`docs/development/`)

## Известные особенности

- `PhotoCommand` отключена (`@Service` и `@Order` закомментированы) — не регистрируется как команда.
- `ReactionCommand.isCommand` всегда `false`: он работает только через `handleReaction`.
- Тесты, которым нужен `.env`/БД, не должны ходить во внешний AI — мокать `AiChatService`.
- В рабочем дереве есть незакоммиченные изменения пользователя — не откатывать и не форматировать чужие правки.
