# KnoxQuest

> **Статус:** Фаза 1 — собираемый ImGui-вертикальный срез и оффлайн-вейвинг ZombieBuddy `2.3.4` завершены (`[OFFLINE-VERIFIED]`); ожидается живая проверка на ПК #1 (`[UNVERIFIED]`).

**KnoxQuest** — независимая открытая визуальная книга квестов для **Project Zomboid Build 42**, вдохновлённая графовыми модами прогрессии вроде Minecraft FTB Quests (не связана с FTB Team и не одобрена ею). Построена по гибридной архитектуре: **Java/ImGui-клиент + чистый Lua-сервер**.

[Read in English (README.md)](README.md)

## Главные принципы

- **Разделение движка и квест-паков:** в `KnoxQuest` хранится только движок, JSON-схемы, стартовая тема и минимальный `example_pack` (1 глава, 4 узла). Авторские и приватные квест-паки подключаются отдельно как внешние JSON-паки.
- **Без сброса одобрения ZombieBuddy:** все графы квестов, таблицы наград и темы лежат **вне** `media/java/client/KnoxQuest_Client.jar`. Правка квестов не меняет SHA-256 JAR-файла и не вызывает повторных запросов в `mod_approvals.json`.
- **Безопасный мультиплеер:** выделенный сервер исполняет **только Lua** (ZombieBuddy автоматически пропускает `media/java/client/` на сервере). Клиент отправляет намерения (`claim`, `submit`, `pin`), а сервер валидирует инвентарь, начисляет награды без дюпа и хранит прогресс по `username`.
- **Совместимость с Project Viewpoint 0.1.7.2 и Intel Arc:** клиентский ImGui-оверлей использует изолированный `ImGuiContext` + `ImGuiImplGl3` с сохранением/восстановлением контекста и FBO, не конфликтуя с Viewpoint, ArcFrame и DeadCountyNights.

## Проверка репозитория (без файлов игры)

```bash
python scripts/validate_all.py
```

## Навигация по документации

Точка входа — [`docs/INDEX.md`](docs/INDEX.md).

## Лицензия

MIT — см. [`LICENSE`](LICENSE) и [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md).
