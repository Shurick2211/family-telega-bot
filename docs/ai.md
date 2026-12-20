# AI-слой (`org.nimko.com.ai`)

## `AiChatService`

Клиент OpenAI-совместимого `chat/completions` (`ai.api-base-url`, Gemini через совместимый endpoint). Бин создаётся в `AppConfig`.

| Метод | Для чего | Системный промпт | Температура |
|---|---|---|---|
| `ask` | обычный диалог | `AI_SYSTEM_PROMPT` (если пуст — «concise assistant») | 0.5 |
| `askNews` / `askNewsWithImage` | `/news` и личный чат `NEWS_CHAT_ID`; при сбое с картинкой повтор без неё | `prompts/news_prompt.txt` | 0.0 |
| `askWithImage` | диалог с фото | `AI_SYSTEM_PROMPT` | 0.5 |
| `askArticle` | `/articles` | `articles_prompt.txt` | 0.3 |
| `askDoc` | `/doc` | `doc_prompt.txt` | 0.3 |
| `askTranslate(system, prompt)` | `/translate` | передаётся вызывающим (`translate_prompt.txt`) | 0.2 |
| `transcribeAudio` / `transcribeVideo` | `/text`, авто-расшифровка | модель `TRANSCRIPTION_MODEL`, системный промпт как у `ask` | 0.5 |

Константы: `MAX_TOKENS=8000`, connect-timeout 30 с, read-timeout 5 мин.

### Ключи и fallback

1. `resolveClients(news)`: для новостей при `ENABLE_SECONDARY=true` первым идёт второй ключ, иначе основной; другой ключ — резерв. Ключ, равный основному, игнорируется.
2. `postWithModelFallback`: при rate limit (429) модель понижается по цепочке `GeminiModelFallback.chainFor(model)`; retryable-ошибки, не связанные с квотой (5xx 500/502/503/504, сетевой `IOException`, маркеры «unavailable/overloaded…»), получают один повтор той же модели: через резервный ключ, если он есть, иначе на том же ключе после паузы `RETRY_DELAY_MILLIS=700`; затем модель понижается. Квота (429) на том же ключе не повторяется. Когда цепочка исчерпана — переключение на резервный ключ, а если и он исчерпан — `AI provider request failed.`. Любая не-retryable ошибка (400, 404, 401…) прерывает обход сразу.
3. Ответ-заглушки: `AI provider is not configured.`, `AI provider request failed.`, `AI provider returned an empty response.` — это не ответы модели, исключения наружу не летят. `isProviderFailure` (используется для повтора `askNewsWithImage` без картинки) считает сбоем только последние две.

### Суточная память ступени модели

Если запрос опустился на модель ниже по цепочке (ответила не стартовая), `AiChatService` запоминает эту ступень (в памяти, отдельно для каждой запрошенной модели) до конца суток. Следующие запросы начинают сразу с неё. С началом новых суток (часовой пояс `app.timezone`, по умолчанию `Europe/Kyiv`) ступень сбрасывается, и первый запрос идёт на старшую модель. После рестарта бота старт тоже со старшей. Ключ не запоминается: запрос всегда начинает с предпочитаемого ключа. Ошибки не-retryable ступень не двигают. Тест: `AiChatServiceKeyFallbackTest`.

### `GeminiModelFallback`

Пакетно-приватный. Имя `gemini-3.8-flash` = префикс + версия + суффикс. Цепочки:

- `-flash`: 3.8 → 3.7 → 3.6 → 3.5, затем семейство `-flash-lite`
- `-flash-lite`: 3.5 → 3.1 (последняя инстанция)
- Всё остальное (чужие провайдеры, preview, TTS, `*-latest`) — цепочка из одной модели.

Список версий — `VERSIONS_BY_FAMILY`, переход — `NEXT_FAMILY`. **Добавлять только существующие модели**: выдуманное имя превратит rate limit в 404. Тесты: `GeminiModelFallbackTest`, `AiChatServiceKeyFallbackTest`.

## `AiChatServiceAudioBook`

TTS для `/book`: `narrateBook(text, progressCallback)` → MP3. Текст делится на реплики по ролям (`RoleSegment`, промпт `roles_prompt.txt`), каждая озвучивается моделью `TTS_MODEL` голосом `TTS_VOICE`; ходит в Gemini `generateContent` напрямую (внутренние records `GenerateContentRequest`, `SpeechConfig`…), склейка через `AudioConverter`.

## Промпты (`src/main/resources/prompts/`)

| Файл | Загрузчик в `BotUtils` | Где используется |
|---|---|---|
| `news_prompt.txt` | `newsPrompt()` | `/news` |
| `articles_prompt.txt` | `articlesPrompt()` | `/articles` |
| `doc_prompt.txt` | `docPrompt()` | `/doc` |
| `book_prompt.txt` | `bookPrompt()` | `/book` |
| `roles_prompt.txt` | `rolesPrompt()` | разбиение книги на роли |
| `translate_prompt.txt` | `translatePrompt()` | `/translate` |

Сборка пользовательского промпта с URL — `BotUtils.prepareNewsPrompt` / `prepareArticlesPrompt`.

## Конфигурация

См. [configuration.md](configuration.md): `AI_API_BASE_URL` (без завершающего `/`), `AI_API_KEY`, `AI_API_KEY_2`, `ENABLE_SECONDARY`, `AI_DEFAULT_MODEL`, `AI_SYSTEM_PROMPT`, `TRANSCRIPTION_MODEL`, `TTS_MODEL`, `TTS_VOICE`.
