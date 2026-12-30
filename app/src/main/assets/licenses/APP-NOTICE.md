# Уведомления о правах и подготовке публикации

- Собственный код и принадлежащие проекту графические материалы: copyright © 2026 Headache Diary project contributors; лицензия GPL-3.0-only, полный текст в [LICENSE](LICENSE). Лицензия не изменяет условия сторонних компонентов.
- В исходном снимке нет сторонних диагностических опросников MIDAS и HIT-6, переводов их вопросов, вариантов, scoring logic или таблиц интерпретации. Идентификаторы остаются только для чтения/экспорта уже сохранённых пользователем результатов. Названия используются для идентификации архивных записей, не для обозначения партнерства или одобрения.
- Права на внешние инструменты не считаются предоставленными: [QualityMetric HIT-6](https://www.qualitymetric.com/wp-content/uploads/2023/11/QM_HIT-6_Guide_Final.pdf), [NIH FITBIR MIDAS](https://fitbir.nih.gov/dictionary/publicData/dataStructureAction%21view.action?dataStructureName=MIDAS&publicArea=true&style.key=FITBIR-style).
- Manrope и Unbounded: SIL OFL 1.1, [полные лицензии и copyright notices](licenses/). Остальные зависимости разрешаются из официальных репозиториев Gradle/.NET, не копируются в это дерево исходников; перед публикацией бинарников проверяются их результирующие уведомления и лицензии.
- Никакие исторические APK, приватные данные, журналы, ключи подписи или credentials не являются частью нового репозитория.

Перед распространением требуется проверка секретов/артефактов и безопасного CI. До первой подписанной публикации — отдельно проверить выделенную OSS подпись, независимый versionCode, ручной перенос архивной копии и разрешения окружения CI.


## Внешние зависимости (не vendored в исходном дереве)

- Kotlin и Kotlin Gradle tooling — Apache-2.0: https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt
- AndroidX (включая Compose, Room, Lifecycle, DataStore, WorkManager, Glance) — Apache-2.0: https://github.com/androidx/androidx/blob/androidx-main/LICENSE.txt
- .NET и WPF — преимущественно MIT, с отдельно лицензируемыми Windows runtime-компонентами: https://github.com/dotnet/wpf/blob/main/LICENSE.TXT и https://github.com/dotnet/core/blob/main/license-information-windows.md
- JUnit 4 — EPL-1.0, только тестовая зависимость: https://github.com/junit-team/junit4/blob/main/LICENSE-junit.txt
- JSON-java — Public Domain, только тестовая зависимость для проверки backup round trip: https://github.com/stleary/JSON-java/blob/master/LICENSE

Точные версии заданы в build-файлах. Для любого выпуска бинарников отдельно проверить и приложить полные notices разрешённых runtime/dependency пакетов, соответствующие фактически собранным версиям; GPL-3.0-only собственного кода не переоформляет чужие лицензии. При необходимости использовать framework-dependent Windows distribution вместо включения сторонних runtime-компонентов.
