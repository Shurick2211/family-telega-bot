# Архитектура

## Слои

```
Telegram ──► impl_bot/telegram/TelegramFamilyBot   (Update → IncomingMessage / ReactionEvent)
                    │
                    ▼
             bot/FamilyBot (abstract)              handleMessage / handleReaction
                    │  выбирает первую подходящую
                    ▼
             bot/commands/* (CommandProcess)       ──► ai/*, services/*, repository/*
                    │ ReplyData | null
                    ▼
             bot/BotSenderService ◄── TelegramBotSenderService
```

`FamilyBot` ничего не знает о Telegram: подкласс только превращает нативные апдейты в `IncomingMessage`/`ReactionEvent` и вызывает `handleMessage`/`handleReaction`. Добавление другого мессенджера = новый пакет `impl_bot/<name>/` с реализациями `FamilyBot`, `BotSenderService`, `MediaFileService`, `IncomingMessage`, `MessengerUser`, `ReactionEvent`.

## Путь сообщения (`FamilyBot.handleMessage`)

1. Скачиваются вложения: фото (`downloadBestPhoto`), аудио/голос, видео/кружок/медиа-документ.
2. Голос OGG → MP3 (`AudioConverter.convertOggToMp3`); из видео извлекается аудиодорожка.
3. Пустые сообщения отбрасываются всегда; неудачная загрузка/конвертация фото, аудио или видео — отбрасывает сообщение, кроме чата `newsChatId` (там обработка продолжается, а авто-расшифровка голоса/видео пропускается).
4. Если в тексте медиа-ссылка (`BotUtils.containsMediaUrl`) — `MediaDownloadService.submitDownload`, дальше обработка не идёт.
5. Голос/видео без команды (не в `newsChatId`): при `AUTO_TRANSCRIBE=true` расшифровка кладётся в контекст чата (`[audio]`/`[video]`), ответа нет; без флага сообщение просто игнорируется.
6. Групповой чат: если сообщение не адресовано боту (упоминание, reply на бота, команда) — текст просто сохраняется в контекст.
7. Диспетчеризация: `commandProcesses.stream().filter(isCommand(normalizeCommand(text))).findFirst()`.
8. `ReplyData` → `sendReply` или `sendNewsReply` (флаг `newsResponse`). `null` — ответ уже отправлен командой сам.

Локаль определяется до обработки (`resolveLocale`): в группе — по языку недавней переписки, иначе по `language_code` пользователя; кладётся в `TranslationContext` (ThreadLocal), откуда её берёт `I18nService`.

## Порядок команд

Все команды `@Order(1)`, взаимоисключающие по `isCommand`. `UnknownCommand` — `@Order(10000)`, ловит любой `/…`. `DefaultMessage` — без `@Order`, ловит текст без `/` и общается с AI в контексте дня.

## Данные

- `chat_context` — реплики чата, включая `[audio]`/`[video]`/`[emotion]` и ответы бота. Ночью чистится: групповые — старше 30 суток, личные — старше 24 часов. Для AI берётся контекст текущего календарного дня; в личных чатах (кроме `newsChatId`) — только последние 3 часа.
- `dayly_summary_chat` — готовые дневные «юмористические» сводки групповых чатов (месячная сводка только отправляется, в БД не пишется).
- Схема управляется Liquibase, Hibernate только валидирует.

## Параллелизм

Пул планировщика — 4 потока (`sched-`). Долгие команды (`/translate`, `/book`, `/doc`, `/articles`) запускаются через `CompletableFuture` и обновляют прогресс редактированием сообщения.
