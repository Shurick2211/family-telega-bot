# Сервисы

## `services/`

| Класс | Назначение |
|---|---|
| `DocumentTranslationService` | Перевод `.docx/.doc/.pdf/.pptx/.ppt`. Текст режется на сегменты с маркерами, группируется в чанки, переводится пулом из 3 параллельных запросов; неполные ответы повторяются, затем переводятся посегментно. Для `.docx/.pptx` исходный файл используется как шаблон (меняется только текст), `.ppt` правится через HSLF, `.doc`/`.pdf` рендерятся в новый `.docx`. Отдаёт прогресс в колбэк. Язык: ISO-код из 30 популярных → JVM-локали → как введено |
| `DocxGeneratorService` | Markdown → `.docx` (Times New Roman, заголовки, списки, абзацный отступ) |
| `BookTextExtractorService` | Достаёт текст из `.txt/.docx/.fb2/.pdf` для `/book` |
| `AudioConverter` | Запускает `ffmpeg` как внешний процесс (`ProcessBuilder`; JAVE даёт только интерфейс `ProcessLocator`) через временные файлы: `convertOggToMp3`, `convertWavToMp3`, `extractAudioFromVideo`, `concatenateWavs`, `concatenatePcmAndConvertToWav/Mp3` (PCM из TTS). Ошибка ffmpeg → `RuntimeException`. Путь к ffmpeg — `util/TermuxFFMPEGLocator` (путь Termux, иначе `ffmpeg` из `PATH`) |
| `MediaDownloadService` | Не Spring-бин: создаётся в `TelegramBotConfig`. В кэшируемом пуле потоков POST `{"url":…}` на `DOWNLOADER_ENDPOINT`; при 2xx шлёт тело как файл (имя — из пути URL, иначе `file.mp4`), при другом статусе/ошибке — текст об ошибке (строки захардкожены на английском, не через i18n). `shutdown()` вызывает `FamilyBot` на остановке |
| `I18nService` | `getTranslate(key[, args])` по локали из `TranslationContext`; при отсутствии ключа возвращает сам ключ и пишет warn |
| `TranslationContext` | ThreadLocal с текущей `Locale` |
| `TermuxService` | `termux-*` команды: батарея, TTS, фото, фонарик, мигание фонарика (работает только на телефоне) |
| `MqttListenerService` | Подписка на `MQTT_TOPICS`, лог сообщений, последнее значение каждого топика в памяти; переподключается сам |
| `ScheduledService` | Крон-задачи (ниже) |
| `dto/BatteryStatusDto` | Ответ `termux-battery-status` |

### `ScheduledService`

| Задача | Расписание (по `app.timezone`) | Действие |
|---|---|---|
| `heartbeat` | каждые 30 мин (`fixedRate`, не по cron) | Лог с временем и статусом батареи; с 08:00 до 21:00 при заряде ≤ 30% — мигает фонариком, озвучивает и пишет «Поставь меня на зарядку!» в `NEWS_CHAT_ID` |
| `clearChatContext` | `CLEAR_CONTEXT_CRON`, 02:00 | Удаляет весь контекст старше 30 дней, а контекст личных (не групповых) чатов — старше 24 часов |
| `sendDailySummary` | `DAILY_SUMMARY_CRON`, 21:30 | Для каждого **группового** чата, где сегодня были сообщения: AI-сводка (юмористический промпт) → в чат и в `dayly_summary_chat`; при ошибке AI чат пропускается |
| `sendMonthlySummary` | `MONTHLY_SUMMARY_CRON`, 21:45 | В последний день месяца — AI-сводка из дневных сводок за месяц → в чат (в БД не сохраняется) |

## `repository/` и `entity/`

- `ChatContextRepository` / `ChatContextEntity` — реплики чата (таблица `chat_context`, флаг `is_group_chat`); статический помощник `getTodayContext(...)` собирает контекст календарного дня (зона Europe/Kyiv) как список JSON-строк сущностей. Для личного чата берутся только записи за последние 3 часа, кроме чата `NEWS_CHAT_ID`.
- `DailySummaryChatRepository` / `DaylySummaryChatEntity` — сохранённые **дневные** сводки (`dayly_summary_chat`: `chat_id`, `text`, `created_at`); `findByChatIdAndCreatedAtBetweenOrderByIdAsc`, `findDistinctChatIdByCreatedAtBetween`.

## `impl_bot/telegram/`

| Класс | Назначение |
|---|---|
| `TelegramFamilyBot` | Long polling consumer; `Update` → `IncomingMessage`/`ReactionEvent` |
| `TelegramBotConfig`, `TelegramBotProperties` | Клиент SDK, свойства `telegram.bot.*` |
| `TelegramBotSenderService` | Реализация `BotSenderService` через Bot API (`RestClient`): текст с `parse_mode=Markdown` (при «can't parse entities» — повтор простым текстом; разбиения длинных сообщений нет), фото (подпись только если ≤ 1024 символов, иначе текст отдельно), документы, аудио, `sendNewsReply` (с кнопкой «получить фото отдельно»), редактирование сообщений, `answerCallbackQuery` |
| `TelegramFileService` | Реализует `MediaFileService`: через `getFile` скачивает лучшее фото, голос/аудио/видео/кружок/документ; `isMediaDocument` — документ с MIME `audio/*` или `video/*`. При ошибке возвращает `null` |
| `TelegramBotUtils` | Статические помощники: текст/подпись сообщения, определение группы, имя автора, reply на бота, URL файла, подпись ≤ 1024, inline-клавиатура новостей и LRU-кэш (200) payload'ов кнопки «фото отдельно». Экранирования и разбиения сообщений здесь нет |
| `messanger/*` | Обёртки Telegram-типов под интерфейсы `bot/messenger` |

## `util/`

- `BotUtils` — загрузчики промптов, `normalizeCommand`, поиск URL, `fetchLinkContext`, `buildUserContentNew` (мультимодальный контент), определение языка группы, `isAddressedToBot`.
- `TranscribedUtils` — выбор транскрипции голос/видео через `AiChatService`.
- `ReadResourceUtils` — чтение ресурсов classpath.
