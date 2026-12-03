# Отчёт о дифференциальном аудите безопасности и качества (Syntara v1.1.0)

## 1. Область проверки
- **Кодовая база**: `app/src/main/java/ru/sfedu/syntara/` + `app/src/main/assets/content/` + `app/schemas/` (Room v1 и v2).
- **Классификация размера**: MEDIUM (20–200 файлов), выполнен фокусный аудит критических путей: Room v2 миграция, парсер/загрузчик JSON-пакетов, валидация ввода, транзакции, манифест и управление состоянием UI.
- **Уровень уверенности**: Высокий (проверены все DAO, `MIGRATION_1_2`, `ContentPackManager`, `MiniJson`, `SyntaraRepository`, `PlacementTestEngine`, `AndroidManifest.xml`).

## 2. Матрица оценки рисков

| Компонент | Уровень риска | Проверка | Статус |
| :--- | :--- | :--- | :--- |
| `data/content/ContentPackManager.kt` | HIGH | Загрузка удалённых пакетов строго ограничена схемой `https://` (любой `http://`, `file://` отклоняется), таймауты 10–12 с, жёсткий лимит размера 2 МБ, каждая колода и карточка проходят через `CardValidator`. | PASS |
| `data/local/SyntaraDatabase.kt` | HIGH | Миграция `MIGRATION_1_2` добавляет колонку `cefr_level`, индекс `index_word_cards_cefr_level`, заполняет уровень карточек из родительских колод и создаёт `custom_grammar_topics` без потери пользовательских данных. | PASS |
| `data/local/dao/Daos.kt` | HIGH | Все SQL-запросы используют типизированные параметры Room (`:deckId`, `:cardId`, `:dateKey`, `:topicId`). Raw SQL и конкатенация отсутствуют. | PASS |
| `data/repository/SyntaraRepository.kt` | MEDIUM | `ensureSeeded` и `importPackFromJson` выполняют идемпотентный merge без дубликатов внутри `database.withTransaction` под защитой `Mutex`. | PASS |
| `domain/engine/SpacedRepetitionEngine.kt` & `ControlTestEngine.kt` | MEDIUM | Исправлена ошибка статуса «Выучено»: успешный контрольный тест переводит слово через `ReviewOutcome.MASTERED` в `LearningStatus.LEARNED`, а интерактивные тренировки — за 2 уверенных ответа (`GOOD`). | PASS |
| `AndroidManifest.xml` | MEDIUM | Добавлено разрешение `INTERNET` исключительно для явного скачивания JSON-пакетов по HTTPS; `android:allowBackup="false"`, включён predictive back (`enableOnBackInvokedCallback="true"`). | PASS |

## 3. Проверка Mobile UX & Material Design 3
- **Touch targets**: кнопки действий, плитки букв (50dp), карточки ответов (58dp+), чипы выбора уровня и кнопка «Пакеты» соответствуют минимуму Android 48dp.
- **Персонализация**: входной тест уровня A1–C1 на первом запуске, цветные CEFR-бейджи на карточках и адаптивная сложность в «Сборе слова» (`Лёгкий`, `Стандарт`, `Сложный`).
- **Доступность**: статусы карточек и результаты проверок всегда сочетают цвет, иконку и текстовую подпись; поддержаны светлая, OLED-тёмная темы и Material You Dynamic Color.

## 4. Покрытие модульными тестами (`testDebugUnitTest`)
- `CardValidatorTest` — валидация колод, карточек, нормализация ответов, расчёт серий (streak).
- `SpacedRepetitionEngineTest` — переходы `NEW → LEARNING → LEARNED` за 2 `GOOD`, немедленное усвоение через `MASTERED`, сброс при `AGAIN`, приоритизация.
- `ControlTestEngineTest` — смешанные вопросы, перевод каждого верного ответа контрольного теста в `LEARNED`, 5-балльная шкала.
- `PlacementTestEngineTest` — классификация A1–C1 по взвешенной шкале.
- `ContentPackManagerTest` — проверка реальных JSON-ассетов (10 колод, 164 слова A1–C1, 18 правил грамматики), round-trip экспорта/импорта, отклонение небезопасных `http://` URL.
- `SeedAndGrammarIntegrityTest` — целостность базовых структур данных.
