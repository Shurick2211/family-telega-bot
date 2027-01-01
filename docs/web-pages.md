# Веб-страницы

Статический HTML лежит в `src/main/resources/static/`; отдаёт его `api/HelloController` (`@RestController`): читает файл из classpath и возвращает как `text/html`. Spring Boot сам отдаёт `static/*` по имени файла, но проект использует **короткие маршруты** через контроллер.

| Маршрут | Файл | Метод |
|---|---|---|
| `/hello` | `static/hello.html` | `hello()` |
| `/nimko_o_cv` | `static/cv.html` | `cv()` |
| `/natalia_cv` | `static/resume_natalia.html` | `natalia_cv()` |
| `/sophiya_cv` | `static/cv_sofia_nimko_new_photo.html` | `sophiya_cv()` |
| `/oleksandr_nimko_ml_cv` | `static/cv_oleksandr_nimko_ml.html` | `oleksandr_nimko_ml_cv()` |
| `/hello` (ссылка) | на странице добавлена кнопка «Китайські картки» → `/china` | — |
| `/china` | редирект 302 на https://nata170282-pixel.github.io/chinese-flashcards/ | `china()` |

## Виджет датчика

`/hello` раз в минуту запрашивает `GET /api/sensor` (`api/SensorController`) и показывает из MQTT уличные
температуру и влажность и комнатные температуру, влажность и давление (мм рт. ст.). Значения старше 10 минут не отдаются (`null`), виджет пишет, что
сенсор недоступен. Эндпоинт публичный.

## Соглашения

- Константа `private static final String XXX_PAGE = "static/<file>.html";` + метод с `@GetMapping(value = "/<route>", produces = MediaType.TEXT_HTML_VALUE)`.
- Страницы самодостаточны: стили и скрипты inline, `<meta charset="UTF-8">`, `viewport`.
- Имена файлов — `snake_case`, маршруты — `snake_case` без `.html`.
- Страницы публичные (нет авторизации) — не класть в них секреты и приватные данные.

Добавление страницы — навык `add-html-page`.
