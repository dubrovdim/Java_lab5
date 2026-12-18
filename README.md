# Лабораторна робота 5. Java 25 та Kotlin: двосторонній інтероп

Виконав: Дубров Дмитро, ІО-41.

Варіант: N = 7, V = 7 mod 3 = 1.

## Завдання

Аналітика розподілених логів та телеметрії вузлів. Java-репозиторій імітує блокувальні I/O-запити тривалістю 150-250 мс і повертає фрагменти логів або null. Kotlin-сервіс паралельно обробляє вказаний діапазон фрагментів включно, підраховує слова ERROR та WARN і формує Java record із результатом та тривалістю виконання.

## Структура

- `src/main/java/ua/kpi/comsys/polyglot/java` - записи LogChunkRequest, LogAnalysisReport, JavaServerLogRepository та контракт JSpecify.
- `src/main/kotlin/ua/kpi/comsys/polyglot/kotlin` - ServerTelemetryProcessor і extension-функція clusterBadge.
- `src/main/java/ua/kpi/comsys/java/HybridApp.java` - Java-клієнт.
- `src/test` - Java та Kotlin тести.

## Механізм взаємодії

- `@NullMarked` визначає ненульові типи за замовчуванням у Java-пакеті. `@Nullable` явно позначає результат fetchLogChunk; Kotlin використовує оператор `?: ""`. Компілятор налаштовано на strict JSpecify, тому передавання nullable-рядка без обробки в countOccurrences є помилкою типізації.
- Кожен фрагмент обробляється окремою корутиною `async(LoomDispatcher)` у межах `coroutineScope`. Диспатчер створюється поверх `Executors.newVirtualThreadPerTaskExecutor().asCoroutineDispatcher()`. Результати об'єднуються за допомогою awaitAll.
- `@JvmOverloads` забезпечує виклик analyzeLogsAsync з Java без передавання параметрів зі значеннями за замовчуванням (startChunk = 0, endChunk = 5). `@JvmStatic` також відкриває статичний фасад із репозиторієм як першим параметром. Обидва повертають CompletableFuture.
- `@Throws(IOException::class)` оголошує IOException у Java ABI. Помилки I/O під час обробки стають причиною виняткового завершення CompletableFuture. Повторний виклик після закриття сервісу відхиляється IOException.
- `@file:JvmName("RepositoryExtensionsKt")` фіксує назву класу для статичного виклику extension-функції з Java. Java-клієнт використовує `RepositoryExtensionsKt.clusterBadge(repo)`.
- Сервіс реалізує AutoCloseable. Java-клієнт закриває його через try-with-resources; статичний фасад закриває власний екземпляр після завершення future.

## Тестові дані

| Сервер | Фрагмент | ERROR | WARN |
| --- | ---: | ---: | ---: |
| SERVER-01 | 0 | 1 | 1 |
| SERVER-01 | 1 | 1 | 1 |
| SERVER-01 | 2 | 0 | 2 |
| SERVER-01 | 3 | 2 | 0 |
| SERVER-01 | 4 (відсутній) | 0 | 0 |
| SERVER-01 | 5 | 1 | 1 |
| SERVER-02 | 0 | 0 | 0 |
| SERVER-02 | 1 | 1 | 1 |
| SERVER-02 | 2 | 0 | 2 |

Для SERVER-01 у діапазоні 0..5 очікується 5 помилок і 5 попереджень. Для SERVER-02 у діапазоні 0..2 - 1 помилка та 3 попередження. Невідомі сервери та фрагменти дають нульові лічильники. Підрахунок виконується для цілих слів, розділених пробільними символами, без урахування регістру.

## Вимоги

- JDK 25 LTS (JAVA_HOME має вказувати на встановлений JDK).
- Gradle Wrapper 9.2.1, Kotlin 2.3.20, Kotlin Coroutines 1.10.2, JSpecify 1.0.0.
- Доступ до Maven Central та Gradle Plugin Portal під час першої збірки.

## Запуск (Windows PowerShell)

```powershell
java -version
.\gradlew.bat clean build
.\gradlew.bat run
```

Лише тести:

```powershell
.\gradlew.bat test
```

Звіт тестів: `build/reports/tests/test/index.html`.

Перевірка байткоду всіх основних Java та Kotlin класів (також виконується під час build):

```powershell
.\gradlew.bat verifyBytecode
Get-ChildItem build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/*.class | ForEach-Object { javap -v $_.FullName | Select-String 'major version' }
```

Очікувана версія байткоду: `major version: 69` (Java 25).

## Запуск (Linux/macOS)

```bash
./gradlew clean build
./gradlew run
./gradlew verifyBytecode
javap -v build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/*.class | grep "major version"
```

## Очікуваний результат запуску

```text
=== Java 25 - Kotlin Polyglot Interop Application ===
Extension Result: === CLUSTER: EU-WEST-COMSYS ===
Processed result: LogAnalysisReport[serverId=SERVER-01, totalErrors=5, totalWarnings=5, durationMs=...]
Static facade result: LogAnalysisReport[serverId=SERVER-02, totalErrors=1, totalWarnings=3, durationMs=...]
```

Тривалість залежить від випадкової затримки I/O та навантаження системи, тому змінюється між запусками.

Тести перевіряють Java records, граничні умови, наявні та відсутні фрагменти, обов'язкову обробку null, Java-фасад і його перевантаження, extension-функцію, паралельність на віртуальних потоках, обробку винятків і звільнення ресурсів. Синхронізація через CountDownLatch у тесті паралельності гарантує, що всі чотири підзадачі мають розпочатися до завершення будь-якої з них.
