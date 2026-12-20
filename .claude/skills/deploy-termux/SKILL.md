---
name: deploy-termux
description: Используй, когда пользователь просит развернуть/задеплоить бота на устройство (телефон с Termux), обновить jar на сервере или перезапустить всё на Termux.
---

# Деплой бота на телефон (Termux)

Прод бота — Android-телефон с Termux (root и Docker нет). Сервисы там крутятся под runit. Код лежит в `~/storage/project`, запускается `bash start.sh` (читает `.env`, стартует `test-bot-project-1.0-SNAPSHOT.jar`).

Деплой = собрать jar → скопировать jar и `.env` → перезапустить сервисы. Всё это пользователь **явно** просил делать; шаги 2–4 меняют боевой сервер, поэтому выполняй их только когда пользователь попросил именно деплой.

## Проверено при создании навыка

Подключение проверено (ssh по ключу, без пароля): `ssh -p 8022 u0_a325@192.168.31.65` отвечает, `~/storage/project` содержит `start.sh`, `.env`, `test-bot-project-1.0-SNAPSHOT.jar` и `.jar.bak` (бэкап прошлой версии). `sv status` показал `run` у `cloudflared`, `ollama`, `postgres`, `sshd`, `telegram-bot`, `vdown`; `ssh-agent` намеренно `down`. `/hello` на `localhost:9091` отдаёт `200`. Перед деплоем всё равно проверь связь (шаг 0).

## Параметры

| Что | Значение |
|---|---|
| Хост (домашняя сеть) | `u0_a325@192.168.31.65`, порт `8022` |
| Хост (извне дома) | ssh-алиас `termux` (через cloudflared; `scp` тогда без `-P`: `scp … termux:storage/project/`) |
| Каталог на телефоне | `~/storage/project` |
| Локальный jar | `/mnt/326018E96018B617/java/test-bot-project/build/libs/test-bot-project-1.0-SNAPSHOT.jar` |
| Локальный `.env` | `/mnt/326018E96018B617/java/test-bot-project/.env` |

## Шаги

### 0. Проверка подключения
```bash
ssh -o BatchMode=yes -o ConnectTimeout=10 -p 8022 u0_a325@192.168.31.65 'echo OK; whoami'
```
Ожидание: `OK` и `u0_a325`. Нет ответа — не начинай деплой: попробуй алиас `termux`, иначе сообщи пользователю.

### 1. Сборка
```bash
cd /mnt/326018E96018B617/java/test-bot-project
./gradlew bootJar
```
Команда именно `./gradlew` (не `./gradle`). Если сборка упала — остановись и покажи ошибку, ничего не копируй. Проверь, что jar свежий: `ls -l build/libs/`.

### 2. Копирование jar и `.env`
Перед заменой сохрани прошлый jar (на телефоне уже так делали): 
```bash
ssh -p 8022 u0_a325@192.168.31.65 'cd ~/storage/project && cp -f test-bot-project-1.0-SNAPSHOT.jar test-bot-project-1.0-SNAPSHOT.jar.bak'
```
```bash
scp -P 8022 /mnt/326018E96018B617/java/test-bot-project/build/libs/test-bot-project-1.0-SNAPSHOT.jar \
  /mnt/326018E96018B617/java/test-bot-project/.env \
  u0_a325@192.168.31.65:~/storage/project/
```
- `.env` содержит секреты: **не читай его, не печатай, не вставляй в вывод**; только копируй файл как есть.
- Если хост недоступен (таймаут) — вероятно, ты не в домашней сети: используй алиас `termux` (см. таблицу). Не подбирай IP/пароли.
- Откат: вернуть `.jar.bak` на место jar и перезапустить `telegram-bot`.
- Если на телефоне нужны обновлённые `start.sh`/`service.sh` — копируй их отдельно и только по просьбе.

### 3. Полный перезапуск всего на Termux

Каталог сервисов: `$PREFIX/var/service`. В неинтерактивной ssh-сессии `SVDIR` не задан, поэтому `sv` вызывай **с полным путём** (`sv restart $PREFIX/var/service/<name>`), иначе будет `unable to change to service directory`.

Сначала посмотри, что запущено:
```bash
ssh -p 8022 u0_a325@192.168.31.65 'export PREFIX=/data/data/com.termux/files/usr; export PATH=$PREFIX/bin:$PATH; sv status $PREFIX/var/service/*'
```
Обычно там: `postgres`, `telegram-bot`, `vdown`, `cloudflared`, `sshd`, `ollama`. Перезапускай **весь фактический список из `sv status`**, а не только бота.

Порядок: сначала `postgres`, затем `telegram-bot`, `vdown`, `ollama`, и только потом `cloudflared` и `sshd` — они держат твой собственный канал. Эти два перезапусти **отвязанной** командой, чтобы обрыв ssh не прервал перезапуск:
```bash
ssh -p 8022 u0_a325@192.168.31.65 '
export PREFIX=/data/data/com.termux/files/usr; export PATH=$PREFIX/bin:$PATH
S=$PREFIX/var/service
for s in postgres telegram-bot vdown ollama; do sv restart $S/$s; done
nohup sh -c "sleep 3; sv restart $S/cloudflared; sv restart $S/sshd" >/dev/null 2>&1 &
'
```
Подгони список под реальный вывод `sv status` (не перезапускай то, чего нет; не поднимай сервисы с `down`, которые намеренно выключены, например `ssh-agent`).

Известные грабли:
- `start.sh` запускает `java` без `exec`: при `sv restart` JVM может остаться сиротой и держать порт 9091 (`Port 9091 was already in use`, цикл рестартов). В `telegram-bot` есть `finish`, который добивает JVM по имени jar; если всё же завис — `pkill -f test-bot-project-1.0-SNAPSHOT.jar`, затем `sv restart $S/telegram-bot`.
- Пока `postgres` стартует, бот ждёт `pg_isready` до 60 с — это нормально.
- После `sshd`/`cloudflared` соединение оборвётся — подожди ~10 с и переподключись для проверки.

### 4. Проверка
```bash
ssh -p 8022 u0_a325@192.168.31.65 '
export PREFIX=/data/data/com.termux/files/usr; export PATH=$PREFIX/bin:$PATH
sv status $PREFIX/var/service/*
ls -l ~/storage/project/test-bot-project-1.0-SNAPSHOT.jar
curl -s -o /dev/null -w "%{http_code}\n" http://localhost:9091/hello
'
```
Ожидание: все нужные сервисы `run`, jar с новой датой, `/hello` → `200`. Логи бота: `$PREFIX/var/service/telegram-bot/log/current` (`tail -n 100`) и ищи `Started Main`/ошибки Liquibase и `Port ... already in use`.

## Правила

- Секреты (`.env`, токены, ключи) не выводить в чат и не логировать.
- Не коммитить и не пушить ради деплоя — деплой идёт напрямую с рабочей копии. Если в рабочем дереве есть незакоммиченные изменения, **предупреди**, что в jar попадут они.
- Не править системные файлы на телефоне (runit-скрипты, `~/.bashrc`, `~/.termux/boot`) без отдельной просьбы.
- Не использовать Docker-файлы (`docker-compose*.yml`) для этого сервера — они для другого окружения.
- В конце коротко сообщи: что собрано, что скопировано, какие сервисы перезапущены, результат проверки.
