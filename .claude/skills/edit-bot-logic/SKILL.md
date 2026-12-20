---
name: edit-bot-logic
description: Use when adding or changing bot commands, message handling, scheduled jobs, i18n texts, reactions, or other bot behavior in this Spring Boot family bot.
---

# Изменение логики бота

Перед работой прочитай `CLAUDE.md`, `docs/architecture.md`, `docs/commands.md`. Не откатывай и не форматируй чужие незакоммиченные правки. `.env` не читай.

## (a) Новая команда

1. Создай класс в `src/main/java/org/nimko/com/bot/commands/<Name>Command.java`: `@Service`, `@Order(1)`, `implements CommandProcess`. Зависимости через конструктор или `@RequiredArgsConstructor`; поля и параметры `final`.
2. `isCommand(final String command)` получает уже нормализованную команду (lowercase, без `@bot`, без аргументов): `return "/name".equals(command);`. Для суффиксов (`/translate-en`) сравнивай префикс сам, как в `TranslateCommand`. Команды `@Order(1)` должны взаимоисключаться; `UnknownCommand` (`@Order(10000)`) ловит любой `/...`, поэтому новая команда обязана иметь `@Order(1)`.
3. `execute(normalizedText, hasPhoto, imageBytes, message, chatId, hasVoice, rawAudioBytes, extractedAudioFromVideoBytes, groupChat, messageId)`: `normalizedText` — полный текст с аргументами (`StringUtils.substringAfter(normalizedText, " ")`).
4. Быстрый ответ: `return new ReplyData(i18nService.getTranslate("bot.<name>.<key>"), false);` (второй параметр `newsResponse`: `true` отправит через `sendNewsReply`).
5. Тяжёлая работа (AI, скачивание, конвертация): проверь входные данные синхронно и ответь ошибкой/usage, затем `CompletableFuture.runAsync(() -> { try { ... } catch (final Exception ex) { log.error(...); botSenderService.sendTextReply(chatId, i18nService.getTranslate("bot.<name>.error", ex.getMessage())); } });` и **`return null`**. Результат шли через `BotSenderService` (`sendTextReply`, `sendDocument`, `sendTextAndGetMessageId` + `editMessageText` для прогресса). Образец: `TranslateCommand`; простой синхронный образец: `DailyCommand`.
6. AI — только через `AiChatService`; промпты — файлом в `src/main/resources/prompts/` и `BotUtils.xxxPrompt()`; вложения скачивай через `MediaFileService`.
7. Реакции: переопредели `handleReaction(ReactionEvent)` (вызывается у всех команд). Если команда только для реакций, `isCommand` возвращает `false` (как `ReactionCommand`).
8. Никаких типов `org.telegram.*` в команде.

## (b) i18n

- Все тексты пользователю — только `i18nService.getTranslate(key, args...)`, ключи `bot.<command>.*`. Не хардкодь строки в Java.
- Добавляй каждый ключ во **все пять** файлов `src/main/resources/`: `messages.properties` (дефолт, украинский), `messages_en`, `messages_uk`, `messages_ru`, `messages_sk`. Не оставляй ключ только в части файлов.
- Плейсхолдеры `{0}` одинаковы во всех языках; апостроф в сообщениях с аргументами удваивай (`''`) — это `MessageFormat`.
- Новая команда: добавь строку в `bot.help` во всех пяти файлах (стык строк через `\n\n\` в конце; строки с эмодзи и `**/cmd**` — по образцу соседних). Сохраняй формат многострочного значения и кодировку файла; не сломай экранирование `\`.
- Проверь: `grep -c "^bot.<name>" src/main/resources/messages*.properties` — число совпадает во всех файлах.

## (c) Диспетчер, группы, автотранскрибация (`bot/FamilyBot.java`)

- `FamilyBot` — мессенджер-независимое ядро. Работай с `IncomingMessage`, `ReactionEvent`, `MessengerUser`, `MediaFileService`, `BotSenderService`. **Нельзя** импортировать `org.telegram.*` вне `impl_bot/telegram/`. Нужен новый признак сообщения — добавь метод в интерфейс `IncomingMessage` и реализуй в `impl_bot/telegram`.
- Порядок в `handleMessage` важен: скачивание/конвертация → отбрасывание пустых → медиа-ссылка → авто-транскрибация голоса/видео (`AUTO_TRANSCRIBE`) → фильтр группы (адресовано боту/reply/команда, иначе только сохранить в контекст) → поиск команды (`findFirst`) → отправка `ReplyData`. Вставляй новую логику в нужное место этой цепочки и не ломай ранние `return`.
- Чат новостей (`newsChatId`) не отбрасывается при неудачных загрузках и не попадает в автотранскрибацию (`isNoNews`) — учитывай это.
- Новое поведение, зависящее от окружения, — через `BotProperties`/`application.yml`, а не константой.
- Локаль: `resolveLocale` кладёт её в `TranslationContext`; в асинхронных задачах локаль в потоке не сохранится — передай её явно, если нужна.
- Обнови раздел «Путь сообщения» в `docs/architecture.md`, если порядок изменился.

## (d) Плановые задачи (`services/ScheduledService.java`)

1. Метод `@Scheduled(cron = "${app.schedule.<name>-cron}", zone = "${app.timezone}")` в `ScheduledService`. Пул — 4 потока, не блокируй надолго.
2. В `application.yml` под `app.schedule`: `<name>-cron: ${<NAME>_CRON:0 0 3 * * *}` (cron Spring, 6 полей, с дефолтом).
3. В `docs/configuration.md` добавь строку таблицы: `<NAME>_CRON`, обязательность «нет», дефолт, назначение.
4. Тексты для чата — через i18n; AI — через `AiChatService`; отправка — `BotSenderService`. Повторяющиеся (`fixedRate`) задачи документируй в `docs/services.md`.

## (e) Изменение БД

- Только новый файл `src/main/resources/db/changelog/changes/NN-<описание>.sql` (следующий номер после последнего, сейчас 03). Заголовок: `--liquibase formatted sql` и `--changeset nimko:NN`.
- Добавь `include` в `db/changelog/db.changelog-master.yml` по образцу существующих. Старые changeSet не правь.
- Обнови `entity/` и `repository/` (`ddl-auto: validate` упадёт при расхождении схемы).
- Опиши таблицу в разделе «Данные» `docs/architecture.md`.

## (f) Тесты

- `src/test/java/...` в том же пакете, что и класс; JUnit 5 + Mockito, образцы — `ScheduledServiceTest`, `BotUtilsTest`.
- Покрывай нетривиальную логику: разбор аргументов команды (`isCommand`/`execute`), fallback, чанкинг, ветки usage/ошибок.
- `AiChatService` и `BotSenderService` мокай; внешний AI, `.env` и реальную БД в тестах не используй. `I18nService` мокай (`getTranslate` возвращает ключ) или используй реальный с `TranslationContext`.
- Для асинхронных команд проверяй, что `execute` вернул `null`, и ожидай результат через `timeout(...)` в Mockito `verify`.

## Чек-лист

- [ ] `./gradlew compileJava compileTestJava -q` проходит
- [ ] `./gradlew test` проходит (или явно сказано, что не запускался)
- [ ] Новые ключи есть во всех пяти `messages*.properties`; команда добавлена в `bot.help`
- [ ] `docs/commands.md` обновлён (таблица команд, раздел «Без команды», контракт при изменении)
- [ ] `docs/services.md` обновлён (сервисы, плановые задачи); при новых настройках — `docs/configuration.md`
- [ ] Нет `org.telegram.*` вне `impl_bot/telegram`; секреты и `.env` не затронуты
