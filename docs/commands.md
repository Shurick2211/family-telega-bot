# Команды бота

Класс команды — в `bot/commands/`. Тексты — ключи `bot.<name>.*` в `messages*.properties`.

| Команда | Класс | Что делает |
|---|---|---|
| `/start` | `StartCommand` | Приветствие (`bot.start`) |
| `/hello` | `HelloCommand` | Отвечает фиксированным приветствием `bot.hello` (без AI) |
| `/help` | `HelpCommand` | Список команд (`bot.help`) |
| `/news` | `NewsCommand` | Переписывает текст/ссылку/фото в новостной пост (`prompts/news_prompt.txt`, второй API-ключ при `ENABLE_SECONDARY`) |
| `/articles` | `ArticlesCommand` | Большая статья → `.docx` (`articles_prompt.txt`, `DocxGeneratorService`) |
| `/doc <запрос>` | `DocCommand` | Документ по запросу → `.docx` (`doc_prompt.txt`) |
| `/book` | `BookCommand` | Файл (`.txt/.docx/.fb2/.pdf`) → драматическая аудиокнига (TTS, `AiChatServiceAudioBook`, роли из `roles_prompt.txt`) |
| `/translate[-xx]` | `TranslateCommand` | Перевод `.docx/.doc/.pdf/.pptx/.ppt` на язык `xx` (по умолчанию `en`) с сохранением форматирования |
| `/text` | `TextCommand` | Расшифровка голоса/аудио/видео/кружка (reply или вложение) |
| `/audio` | `AudioCommand` | Аудиодорожка из видео/кружка (вложение или reply на видео/кружок/медиа-документ) → MP3-файл |
| `/speak <текст>` | `SpeakCommand` | Озвучка на устройстве через Termux TTS (`termux-tts-speak`); текст без аргумента — подсказка `bot.speak.usage`; в чат ничего не шлёт, кроме ошибки |
| `/light` | `LightCommand` | Переключатель фонарика телефона (Termux): состояние хранится в памяти бота, отвечает «включён/выключен» |
| `/sensor` | `SensorCommand` | Показания из MQTT со временем получения: улица (`temp-hum/temperature`, `…/humidity`) и комната (`temp-hum/room/temperature`, `…/humidity`, `…/pressure`); без значений (или при выключенном приёме) — «сенсор недоступен»; нужен `MQTT_ENABLED=true` |
| `/photo` | `PhotoCommand` | Снимок камерой телефона (**отключена**: `@Service` и `@Order` закомментированы; в коде фронтальная камера, если в тексте есть «1») |
| `/context` | `ContextCommand` | Только показывает контекст дня текущего чата (JSON-записи `chat_context` за сегодня, как их видит AI); ничего не сбрасывает. Пусто — `bot.context.empty` |
| `/daily dd-MM-yyyy` | `DailyCommand` | Показывает сохранённые дневные сводки текущего чата за дату (из `dayly_summary_chat`; сутки считаются по системной зоне JVM) |
| реакции | `ReactionCommand` | Не команда: `handleReaction` пишет `[emotion] …` в контекст |
| `/…` неизвестная | `UnknownCommand` | Сообщение «неизвестная команда» |
| текст без `/` | `DefaultMessage` | Диалог с AI с учётом контекста дня; в `NEWS_CHAT_ID` (личный чат) текст/фото обрабатываются как новости (`askNews`), контекст не пишется |

## Без команды

- **Ссылка на видео** (TikTok, YouTube…) — `MediaDownloadService` отправляет её на `DOWNLOADER_ENDPOINT` и присылает файл (проверяется раньше групповой фильтрации и диспетчера, поэтому срабатывает в любом чате).
- **Голос/видео без команды** (в любом чате, кроме `NEWS_CHAT_ID`) — при `AUTO_TRANSCRIBE=true` молча расшифровывается в контекст.
- **Группа**: бот отвечает, только если его упомянули, ответили ему или это команда; остальное пишется в контекст.

## Контракт команды

```java
boolean isCommand(String normalizedCommand);          // сравнение с "/name" (уже lowercase, без @bot)
ReplyData execute(normalizedText, hasPhoto, imageBytes, message, chatId,
                  hasVoice, rawAudioBytes, extractedAudioFromVideoBytes,
                  groupChat, messageId);              // ReplyData(text, newsResponse) или null
default void handleReaction(ReactionEvent e) {}       // опционально
```

`normalizedText` — полный текст сообщения с аргументами; `isCommand` получает только саму команду (`BotUtils.normalizeCommand`). Команды с суффиксом (`/translate-en`) сравнивают префикс сами.

## Обращения без слеша (префиксы)

Обработка в `FamilyBot.handleMessage` до списка команд:

- **«бот» / «айрис»** (первое слово, регистронезависимо) — диалог через `AiChatService`; запятая/двоеточие после префикса отрезаются.
- **«лама» / «lama»** — ответы локальной модели Ollama (`LocalAiChatService`, `prompts/lama.txt`); проверяется до «бот»/«айрис». Видит переписку чата (не более 2000 символов) но не пишет в неё: свои вопросы и ответы помнит отдельно (`LamaMemory`). Зовётся также через «@бот лама …» и реплаем на своё сообщение (подписано «🦙 Лама:»).

Как добавить команду — навык `edit-bot-logic`.
