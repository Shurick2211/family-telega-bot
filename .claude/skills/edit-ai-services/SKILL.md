---
name: edit-ai-services
description: Use when changing AI services - models, Gemini fallback chain, API keys, temperature, prompts, transcription/TTS, or adding a new AI method.
---

# Правка AI-сервисов

## Карта файлов

- `src/main/java/org/nimko/com/ai/AiChatService.java` — chat completions, ключи, fallback, `ask*`, `transcribeAudio/Video`
- `.../ai/GeminiModelFallback.java` — цепочки моделей (пакетно-приватный)
- `.../ai/AiChatServiceAudioBook.java` — TTS для `/book` (Gemini `generateContent` напрямую)
- `.../config/AppConfig.java` — бины `AiChatService`, `AiChatServiceAudioBook` (`transcription-model`, `tts-model`, `tts-voice` через `@Value`)
- `.../config/AiChatProperties.java` — record для префикса `ai.*`, `isConfigured()`
- `src/main/resources/application.yml` — секция `ai:` и `transcription-model`, `tts-model`, `tts-voice`
- `src/main/resources/prompts/*.txt` + загрузчики в `util/BotUtils.java`
- Тесты: `src/test/java/org/nimko/com/ai/` (`GeminiModelFallbackTest`, `AiChatServiceKeyFallbackTest`, `AiChatServiceAudioBookTest`)
- Документация: `docs/ai.md`, `docs/configuration.md`

## Жёсткие правила

- AI-вызовы только через `AiChatService`. Не создавай `RestClient` к провайдеру в командах и сервисах.
- Не коммить, не печатай и не читай значения ключей и `.env`. Правь только имена переменных.
- `AI_API_BASE_URL` без завершающего `/` (иначе ломается POST); не нормализуй это молча и не пиши в примерах URL со слэшем.
- Тесты не ходят во внешний AI: мокай `AiChatService`/HTTP-клиент.
- Не чини чужие незакоммиченные правки в `ai/` — дополняй, не откатывай и не переформатируй.
- Java 17, отступ 2 пробела, строка до 100 символов, параметры `final`, логи на английском.

## Рецепты

### (a) Новый AI-метод в `AiChatService` с системным промптом

1. Создай `src/main/resources/prompts/<name>_prompt.txt`.
2. В `BotUtils` добавь `public static String <name>Prompt() { return readResourceFile("prompts/<name>_prompt.txt"); }` рядом с остальными.
3. В `AiChatService` добавь `public String ask<Name>(final String prompt)` по образцу `askDoc`: лог + `askInternalWithSystem(prompt, BotUtils.<name>Prompt())`. Нужна другая температура — перегрузка `askInternalWithSystem(prompt, system, temperature)` и новая константа (как `TRANSLATION_TEMPERATURE`).
4. Не обходи `askInternalWithSystem`/`postWithModelFallback`: там fallback моделей и второй ключ.
5. Если промпт собирается с URL/контекстом — вынеси `prepare<Name>Prompt` в `BotUtils`.
6. Добавь тест (мок HTTP/AI), строку в таблицы `docs/ai.md` (методы и промпты).

### (b) Цепочка fallback Gemini

1. Правь только `GeminiModelFallback` (`VERSIONS_BY_FAMILY`, `NEXT_FAMILY`).
2. Добавляй только реально существующие модели: выдуманное имя превращает rate limit (429) в 404.
3. Чужие провайдеры, preview, TTS и `*-latest` остаются цепочкой из одной модели — не ломай это.
4. Обнови `GeminiModelFallbackTest` (новые цепочки, граничные случаи) и описание цепочек в `docs/ai.md`.
5. Если поменялся дефолт модели — синхронизируй `application.yml` и `docs/configuration.md`.

### (c) Ключи и второй ключ

- Логика в `resolveClients(news)`: при `ENABLE_SECONDARY=true` второй ключ первый для новостей, основной — резерв; ключ, равный основному, игнорируется.
- Переход на резервный ключ происходит после исчерпания цепочки моделей (`postWithModelFallback`); 429 понижает модель, 503 — один повтор через `RETRY_DELAY_MILLIS`, прочие ошибки обрывают обход.
- Заглушки `NOT_CONFIGURED`/`REQUEST_FAILED`/`EMPTY_RESPONSE` учитываются в `isProviderFailure` — при новых заглушках обнови его.
- Меняя логику, обнови `AiChatServiceKeyFallbackTest` и раздел «Ключи и fallback» в `docs/ai.md`.
- `AiChatProperties.isConfigured()` требует второй ключ при `enableSecondary` — учитывай при изменениях.

### (d) Новое свойство конфигурации

1. Поле в `AiChatProperties` (record) либо отдельный `@Value` в `AppConfig` (как `tts-voice`) для не-`ai.*` настроек.
2. `application.yml`: `ключ: ${ENV_NAME:default}`. Дефолт задавай, где разумно; для секретов дефолта нет.
3. Добавь имя переменной в `.env.example`/`docker-compose*.yml`, если они есть (значения секретов не трогай и не читай `.env`).
4. Строка в таблице `docs/configuration.md` (обязательность, дефолт, описание); в `docs/ai.md` — если влияет на AI.
5. Конструктор record изменился — поправь все `new AiChatProperties(...)` в тестах (`grep -rn "new AiChatProperties" src/`).

### (e) TTS / аудиокнига

- `AiChatServiceAudioBook.narrateBook(text, progressCallback)`: разбиение на роли (`roles_prompt.txt`, `RoleSegment`) → озвучка `TTS_MODEL` голосом `TTS_VOICE` → склейка через `AudioConverter` (ffmpeg, MP3).
- Изменения формата запроса — во внутренних records (`GenerateContentRequest`, `SpeechConfig`…).
- Транскрипция — `transcribeAudio/Video` в `AiChatService`, модель `TRANSCRIPTION_MODEL`; клиент общий с чатом.
- Тест — `AiChatServiceAudioBookTest` (без реальных вызовов TTS и ffmpeg, мокай `AudioConverter`).
- Обнови раздел `AiChatServiceAudioBook` в `docs/ai.md` и при новых переменных — `docs/configuration.md`.

## Проверка

```bash
./gradlew compileJava compileTestJava -q
./gradlew test --tests '*ai*'
```

Перед завершением: `docs/ai.md` обновлён, секреты и `.env` не затронуты, в отчёте скажи, что именно запускалось.
