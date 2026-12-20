---
name: termux-logs-fix
description: Используй, когда нужно прочитать логи всех запущенных сервисов на телефоне (Termux), найти ошибки и проблемы (бот, postgres, vdown, cloudflared, ollama, sshd) и исправить их на устройстве.
---

# Логи и починка сервисов на Termux

Телефон с Termux — прод бота (root и Docker нет, всё под runit). Связанный навык развёртывания — `deploy-termux`.

## Доступ

```bash
ssh -o BatchMode=yes -o ConnectTimeout=10 -p 8022 u0_a325@192.168.31.65 '<команда>'
```
Вне дома — алиас `ssh termux '<команда>'`. Нет ответа — остановись и сообщи пользователю, не подбирай IP/пароли.

В каждую удалённую команду добавляй начало (неинтерактивная сессия не знает `PREFIX` и `SVDIR`):
```bash
export PREFIX=/data/data/com.termux/files/usr; export PATH=$PREFIX/bin:$PATH; S=$PREFIX/var/service
```
`sv` вызывай только с полным путём: `sv status $S/<name>`.

## Где лежат логи (проверено 20.12.2026)

| Сервис | Лог |
|---|---|
| `telegram-bot` (Spring Boot) | `$S/telegram-bot/log/current` (svlogd; ротация `@….u/.s` рядом, формат строк `YYYY-MM-DD_HH:MM:SS.xxx …`) |
| `postgres` | `$PREFIX/var/log/sv/postgres/current` |
| `vdown` (python, скачивание видео) | `~/storage/download_project/server.log` (у сервиса нет svlogd) |
| `cloudflared` | `$PREFIX/var/log/cloudflared/current` |
| `ollama` | `$PREFIX/var/log/sv/ollama/current` |
| `sshd` | `$PREFIX/var/log/sv/sshd/current` |
| `ssh-agent` | выключен намеренно (`down`), не трогать |

Каталог данных postgres — `~/pg_native_data`. Приложение лежит в `~/storage/project`.

## Шаги

### 1. Снимок состояния
```bash
sv status $S/*; free -m; df -h ~ | tail -1; uptime
```
Что смотреть: сервис не `run` или с маленьким аптаймом (часто перезапускается), `free` у Mem < 200 МБ при малом `available`, диск почти полон.

### 2. Прочитать логи всех сервисов
Не читай логи целиком — они большие (у бота сотни КБ). Для каждого:
```bash
tail -n 200 <лог>
grep -E "ERROR|WARN|Exception|FATAL|Caused by|OutOfMemory|already in use|refused" <лог> | tail -n 50
```
Для бота дополнительно ищи `Started Main` (успешный старт), ошибки Liquibase/Hibernate, `Port 9091 was already in use`, `429`/`AI provider request failed` (AI-квоты), `Telegram` (ошибки long polling). Сгруппируй однотипные ошибки и посчитай повторы (`sort | uniq -c | sort -rn | head`).

Секреты (токены, ключи в URL или заголовках) в выводе **маскируй** и не вставляй в ответ.

### 3. Диагностика → причина
Сопоставь ошибки с типичными причинами:

| Симптом | Вероятная причина | Исправление |
|---|---|---|
| `Port 9091 was already in use`, цикл рестартов | осиротевшая JVM (`start.sh` без `exec`) | `pkill -f test-bot-project-1.0-SNAPSHOT.jar; sv restart $S/telegram-bot` |
| Бот падает на подключении к БД | postgres не поднят / ещё стартует | `sv status $S/postgres`; `pg_isready -h 127.0.0.1`; `sv restart $S/postgres`, затем бот |
| `OutOfMemoryError`, нехватка RAM | JVM `-Xmx1024m` + ollama держит модель | проверь `ps`/`free`; `sv restart` ollama или выгрузить модель; не менять `-Xmx` без просьбы |
| `429`, `AI provider request failed` | квота AI-ключа / неверный base URL | см. навык `edit-ai-services`; base URL без завершающего `/`; не печатать ключи |
| `Translation key not found` | нет ключа в `messages*.properties` | правка в репозитории (навык `edit-bot-logic`), затем деплой |
| Liquibase/Hibernate `validate` падает | схема БД не совпала с сущностью | правка в репозитории, новая миграция; на устройстве БД вручную не менять без просьбы |
| `vdown`: 5xx/трейс python | сбой downloader/зависимости | `tail server.log`; `sv restart $S/vdown`; зависимости — в `~/storage/download_project/.venv` |
| `cloudflared` reconnect/`failed to connect` | нет интернета/токен | проверь сеть (`ping -c1 1.1.1.1`), `sv restart $S/cloudflared` |
| `sshd` цикл рестартов | порт 8022 занят ручным `sshd` | `pkill` ручного мастера, runit займёт порт |

### 4. Исправление

Порядок от безопасного к рискованному:
1. **Перезапуск сервиса** (`sv restart $S/<name>`) — допустимо сразу, если логи подтверждают причину. Порядок: `postgres` → `telegram-bot`/`vdown`/`ollama` → `cloudflared`/`sshd` (последние два — отвязанно: `nohup sh -c "sleep 3; sv restart …" &`, иначе оборвёшь свой ssh).
2. **Добить зависшие процессы** (`pkill -f <уникальная часть команды>`) — после проверки `ps` того, что именно убиваешь.
3. **Дисковое место**: чистить только очевидно лишнее (старые `@….u` в логах svlogd, `.jar.bak` старше нужного) и **спросить пользователя** перед удалением.
4. **Ошибки в коде** (бот): исправь в репозитории, соберите и разверните навыком `deploy-termux`. На устройстве код не правь.
5. **Конфиг на телефоне** (`.env`, runit-скрипты `run`/`finish`, `~/.termux/boot`, `~/.bashrc`): меняй только с явного согласия пользователя; перед правкой делай бэкап (`cp file file.bak-$(date +%Y%m%d)`).

Нельзя без отдельной просьбы: удалять данные БД (`~/pg_native_data`), `DROP`/`DELETE` в базе, перезагружать телефон, обновлять пакеты (`pkg upgrade`), менять `-Xmx`, включать выключенные сервисы (`ssh-agent`), выводить содержимое `.env`.

### 5. Проверка после исправления
```bash
sv status $S/*
tail -n 50 $S/telegram-bot/log/current
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:9091/hello
```
Ожидание: нужные сервисы `run` с растущим аптаймом, новых `ERROR` нет, `/hello` → `200`. Подожди 30–60 с и перепроверь: цикл рестартов виден по аптайму в секундах.

## Отчёт пользователю

Коротко: какие сервисы и логи прочитаны; найденные проблемы (с количеством повторов и временем последнего); что исправлено и как; что осталось и требует решения пользователя; результат проверки.
