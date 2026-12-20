---
name: add-html-page
description: Используй, когда пользователь просит добавить/создать HTML-страницу, сайт, резюме (CV) или лендинг, который должно отдавать приложение.
---

# Добавление HTML-страницы

Страницы лежат в `src/main/resources/static/`, отдаются через `api/HelloController` по коротким маршрутам. Описание — `docs/web-pages.md`.

## Шаги

1. **Уточни** маршрут и имя файла, если пользователь их не дал (и что должно быть на странице). Оба — `snake_case`: маршрут без `.html` (`/my_page`), файл `my_page.html`.
2. **Создай** `src/main/resources/static/<snake_case>.html`:
   - самодостаточный файл: CSS и JS только inline, без внешних зависимостей, где можно;
   - `<!DOCTYPE html>`, `<html lang="...">`, `<meta charset="UTF-8">`, `<meta name="viewport" content="width=device-width, initial-scale=1.0">`, `<title>`;
   - стиль ориентируй на `static/hello.html` (CSS-переменные в `:root`, `box-sizing`, шрифт Segoe UI/Arial, адаптивность).
3. **Добавь в `HelloController`** константу `XXX_PAGE` (рядом с остальными `*_PAGE`) и метод по точному образцу существующих (отступ 2 пробела, строка ≤ 100 символов, `throws IOException`, импорты уже есть):

   ```java
   private static final String MY_PAGE = "static/my_page.html";

   @GetMapping(value = "/my_page", produces = MediaType.TEXT_HTML_VALUE)
   public String my_page() throws IOException {
     return new ClassPathResource(MY_PAGE)
         .getContentAsString(StandardCharsets.UTF_8);
   }
   ```

   Имя метода — как маршрут (`snake_case`, как в `natalia_cv()`).
4. **Проверь коллизии:** `grep -rn '@GetMapping\|@RequestMapping' src/main/java` — маршрут не должен совпадать с существующими (в том числе в других контроллерах и Actuator), а файл — с уже имеющимся в `static/`.
5. **Обнови `docs/web-pages.md`:** добавь строку в таблицу (маршрут | файл | метод).
6. **Проверь:** `./gradlew compileJava -q`. По желанию запусти приложение (`./gradlew bootRun`, нужен `.env` и БД) и выполни `curl -i localhost:8080/<route>` — ожидай `200` и `Content-Type: text/html`. Порт возьми из `application.yml`.

## Правила

- Страницы публичные, без авторизации: никаких секретов, токенов, `.env`-значений и приватных данных (телефоны, адреса, документы) без явного согласия пользователя.
- Не трогай другие страницы и существующие методы контроллера — только добавляй новые.
- В рабочем дереве есть чужие незакоммиченные правки (в т.ч. в `static/*.html`) — не откатывай, не форматируй, не правь их.
- Не коммить, пока пользователь не попросил.
- В конце кратко сообщи маршрут, созданный файл и результат проверки.
