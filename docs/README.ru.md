<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <strong>Русский</strong></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="Главный экран TVAppStore: карусель выбора редакции и полки приложений"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.0-0969da?style=flat" alt="Версия 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="Лицензия MIT"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Поддержка Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore — открытый магазин приложений для Android TV / Google TV.</strong><br>583 open-source TV-приложения, управление пультом, офлайн-каталог, проверка загруженного APK.</p>

<p align="center"><strong><a href="#download">Скачать</a></strong> &nbsp;·&nbsp; <a href="#features">Возможности</a> &nbsp;·&nbsp; <a href="#screenshots">Скриншоты</a> &nbsp;·&nbsp; <a href="#install-and-use">Установка и использование</a> &nbsp;·&nbsp; <a href="#development">Разработка</a> &nbsp;·&nbsp; <a href="#project-layout">Структура проекта</a></p>

<a name="download"></a>

## Скачать

Текущая версия **TVAppStore 0.2.0** для **Android TV / Google TV (Android 8.0+, minSdk 26)**.

| Я хочу... | Начните здесь |
| :--- | :--- |
| Получить APK для ТВ | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (официальный релиз ещё не опубликован; после публикации его также найдёт проверка обновлений в приложении: **Настройки → Проверить обновления**) |
| Собрать самому | См. [Разработка](#development): `gradle :app:assembleDebug` |
| Установить на ТВ | [Установка и использование](#install-and-use) · USB-накопитель · ADB |
| Добавить или исправить приложение | [Данные каталога](#project-layout) · `catalog-builder/` · GitHub Issues |
| Исходный код и лицензия | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [MIT](../LICENSE) |

<a name="features"></a>

## Возможности

**Главный экран (Обзор)**: карусель «Выбор редакции» (влево/вправо) и полки: Выбор редакции, Топ-чарты, Медиа и развлечения, Лаунчеры и инструменты, Все приложения — сортировка по оценкам, свежести и полноте данных.

**Категории**: 9 категорий, 583 приложения — Системные инструменты 126, Лаунчеры 104, IPTV 103, Стриминг 87, Медиацентр 66, Видеоплееры 42, Браузеры для ТВ 24, Файловые менеджеры 21, Игры 10.

**Поиск**: китайский, английский, пиньинь, инициалы и имя пакета; например, `tv` найдёт ТВ-приложения.

**Страница приложения**: звёзды и загрузки GitHub, категория, размер и версия пакета, open-source лицензия, дата последнего обновления, несколько реальных скриншотов с полноэкранным просмотром (влево/вправо пультом), описание, QR-код исходников и запрашиваемые разрешения.

**Скачивание и установка**: автоматический выбор зеркал в материковом Китае, докачка HTTP Range; после загрузки проверяются размер и SHA-256, затем APK передаётся системному установщику, с отдельными подсказками для прошивок Huawei (Pure Mode), TCL, Skyworth и YunOS.

**Обновление приложения**: проверяет версию самого TVAppStore в GitHub Releases, скачивает, проверяет и устанавливает.

**Опыт на ТВ**: полная навигация D-pad с запоминанием фокуса, локальный кэш offline-first, интерфейс на английском и упрощённом китайском (следует системному языку, можно менять в настройках), клавиша `MENU` / `M` открывает настройки на любом экране.

<a name="screenshots"></a>

## Скриншоты

<p align="center">
  <a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="49%" alt="Главный экран"></a>
  <a href="screenshots/en/categories.jpg"><img src="screenshots/en/categories.jpg" width="49%" alt="Категории"></a>
</p>
<p align="center"><sub>Обзор: выбор редакции и полки приложений</sub> &nbsp;&nbsp;&nbsp; <sub>Категории: фильтр по категориям</sub></p>

<p align="center">
  <a href="screenshots/en/search.jpg"><img src="screenshots/en/search.jpg" width="49%" alt="Поиск"></a>
  <a href="screenshots/en/detail-top.jpg"><img src="screenshots/en/detail-top.jpg" width="49%" alt="Страница приложения"></a>
</p>
<p align="center"><sub>Поиск: китайский / английский / пиньинь / инициалы / пакет</sub> &nbsp;&nbsp;&nbsp; <sub>Детали: звёзды, загрузки, лицензия, дата обновления</sub></p>

<p align="center">
  <a href="screenshots/en/detail-preview.jpg"><img src="screenshots/en/detail-preview.jpg" width="49%" alt="Превью, описание и разрешения"></a>
  <a href="screenshots/en/lightbox.jpg"><img src="screenshots/en/lightbox.jpg" width="49%" alt="Просмотр скриншотов"></a>
</p>
<p align="center"><sub>Превью, описание и разрешения</sub> &nbsp;&nbsp;&nbsp; <sub>Просмотр: влево/вправо пультом</sub></p>

<p align="center">
  <a href="screenshots/en/settings.jpg"><img src="screenshots/en/settings.jpg" width="49%" alt="Настройки"></a>
  <a href="screenshots/en/update.jpg"><img src="screenshots/en/update.jpg" width="49%" alt="Обновление ПО"></a>
</p>
<p align="center"><sub>Настройки: язык и версия</sub> &nbsp;&nbsp;&nbsp; <sub>Обновление ПО: проверка GitHub Releases</sub></p>

[Скриншоты на упрощённом китайском](../README.md#截图) · [Скриншоты на японском](README.ja.md#スクリーンショット)

> Интерфейс приложения пока только на **English** и **简体中文**; скриншоты сделаны в английском интерфейсе.

<a name="install-and-use"></a>

## Установка и использование

<details>
<summary>Установка с USB-накопителя</summary>

Скопируйте собранный APK (или скачанный из Releases) на флешку, вставьте в телевизор, откройте штатным файловым менеджером и разрешите установку по подсказке системы. После установки приложение появится в списке приложений.
</details>

<details>
<summary>Установка через ADB</summary>

Включите на ТВ режим разработчика и отладку по USB, затем на компьютере:

```bash
adb connect <IP телевизора>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

Скрипт `scripts/start-tv-emulator.ps1` запускает эмулятор Android TV и устанавливает отладочную сборку — удобно сначала попробовать на компьютере.
</details>

<details>
<summary>Предупреждение «неизвестные источники» при первой установке</summary>

TVAppStore устанавливает приложения через системный установщик, которому нужно разрешение на установку из неизвестных источников. Следуйте подсказке, разрешите установку для TVAppStore и вернитесь — установка продолжится. На Huawei/Honor (Pure Mode, расширенная защита), TCL/FFALCON, Skyworth/Coocaa и YunOS приложение покажет конкретные подсказки.
</details>

<details>
<summary>Почему в материковом Китае приходится немного подождать</summary>

GitHub и F-Droid там часто ограничивают или недоступны напрямую. TVAppStore при запуске в фоне проверяет доступные зеркала, предпочитает самое быстрое для иконок и скриншотов, а APK скачивается через зеркала с докачкой. Пропускная способность зеркал ограничена, поэтому первые превью на странице приложения могут загружаться несколько секунд.
</details>

<details>
<summary>Безопасны ли загрузки? Есть ли проверка?</summary>

После загрузки проверяются размер файла и SHA-256 (если каталог его предоставляет), и пакет с ошибкой проверки не устанавливается. В каталоге только открытые проекты; на странице приложения видны источник данных (GitHub / F-Droid), лицензия и QR-код репозитория.
</details>

<details>
<summary>Смена языка интерфейса и проверка обновлений</summary>

Нажмите клавишу `MENU` пульта (или `M` на клавиатуре) на любом экране, чтобы открыть настройки: интерфейс доступен на English и 简体中文 и по умолчанию следует системному языку ТВ. «Проверить обновления» обращается к GitHub Releases.
</details>

<details>
<summary>Список приложений доступен офлайн?</summary>

При первом запуске каталог из APK импортируется в локальную базу данных. После этого обзор, поиск и страницы приложений работают без сети; соединение нужно только для иконок, скриншотов и APK.
</details>

<a name="development"></a>

## Разработка

**Сборщик каталога (Python 3.12+)**: обнаружение, первичный отбор, анализ метаданных и APK, дедупликация, проверка и генерация нормализованного каталога.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # полный конвейер: discover -> analyze -> verify -> collect-assets -> build
python -m unittest discover -s tests -v
```

**ТВ-приложение (Kotlin + Jetpack Compose for TV)**:

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Требуются JDK 17, Android SDK 35 и Gradle 8.11. CI — [.github/workflows](../.github/workflows): `build-and-publish.yml` запускает юнит-тесты и проверяет схему каталога, `discover-incremental.yml` инкрементно находит новые приложения.

Подробнее: [Архитектура и поток данных](ARCHITECTURE.md) · [Соответствие полей Python ↔ Schema ↔ Kotlin](DATA_MODEL_MAPPING.md) · [ADR 001](ADR/001-core-architecture.md)

<a name="project-layout"></a>

## Структура проекта

TVAppStore состоит из двух независимых, но согласованных частей:

- **`catalog-builder/`** (Python 3.12+): автоматическое обнаружение, первичный отбор, анализ метаданных и APK, оценка ТВ-совместимости, дедупликация, ручная модерация, генерация нормализованного каталога, проверка схемы и подпись каталога.
- **`android-app/`** (Kotlin + Jetpack Compose for TV): локально-ориентированный клиент магазина с кэшем, работой офлайн и управлением с D-pad.

```text
TVAppStore/
├── android-app/              # Клиент Android TV (Kotlin + Compose for TV)
├── catalog-builder/          # Движок обнаружения и сборщик каталога на Python
│   ├── discovery/            # Адаптеры источников (GitHub / F-Droid / ...)
│   ├── analyzer/             # Отбор, анализ APK/manifest/оборудования и ТВ-совместимости
│   ├── metadata/             # Парсинг README/релизов, сбор изображений и классификаторы
│   ├── scoring/              # Движок оценки ТВ-совместимости
│   ├── deduplication/        # Дедупликация из нескольких источников
│   ├── verification/         # Проверка APK и доверия к источнику
│   ├── storage/              # База SQLite и миграции
│   ├── generator/            # Генерация, валидация и оптимизация ресурсов
│   ├── config/               # Конфиг: keywords / categories / sources / scoring
│   └── tests/                # Юнит- и контрактные тесты
├── schema/
│   └── catalog.schema.json   # Единый контракт каталога для Python и Kotlin
├── docs/                     # Архитектура, соответствие полей, ADR и локализованные README
├── scripts/                  # Локальные скрипты, например запуск эмулятора
└── .github/workflows/        # CI сборки каталога и инкрементного обнаружения
```

Текущий каталог: 583 приложения (GitHub 567, F-Droid 22), 2 250 скриншотов, суммарно 732 734 звезды и 35 623 152 загрузки.

<a name="license"></a>

## Лицензия и благодарности

Проект распространяется под [лицензией MIT](../LICENSE). Все приложения в каталоге — открытые проекты; права и лицензии принадлежат их авторам. TVAppStore лишь обнаруживает, упорядочивает и устанавливает их, не изменяя содержимое. Спасибо за открытый код [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv), [SmartTube](https://github.com/yuliskov/SmartTube), [Moonlight](https://github.com/moonlight-stream), [HaloTV](https://github.com/Null9797/halo-tv) и другим, а также F-Droid за метаданные приложений.

Отзывы и проблемы: [GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)