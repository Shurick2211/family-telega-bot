# 004 — план реализации: приём сообщений из MQTT и `/sensor`

- **Спека:** [spec.md](spec.md)
- **Статус:** in-progress

## Подход

Eclipse Paho (`MqttAsyncClient`): чистая Java, работает в Termux. Spring Integration MQTT отвергнут как
лишний слой. Первое подключение повторяется по расписанию, дальше переподключает сам Paho.

## Задачи

- [x] 1. Настройки `mqtt.*` и `MqttListenerService`
- [x] 2. `SensorCommand`, i18n во всех 5 файлах
- [x] 3. Тесты
- [x] 4. `./gradlew compileJava compileTestJava -q` и `./gradlew test`
- [x] 5. Обновить `docs/`
- [ ] 6. Сквозная проверка на телефоне (после деплоя)
