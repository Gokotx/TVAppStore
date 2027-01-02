<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <a href="README.ko.md">한국어</a> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <strong>Русский</strong></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="Главный экран TVAppStore: карусель выбора редакции и полки приложений"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.0-0969da?style=flat" alt="Версия 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="Лицензия GPL-3.0"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Поддержка Android 8.0+"></a>
</p>

<p align="center"><strong>TVAppStore — открытый магазин приложений для Android TV / Google TV.</strong><br>Автоматически собирает адаптированные для ТВ open-source приложения с GitHub, чтобы их можно было скачать и использовать прямо на телевизоре: управление пультом, офлайн-каталог, проверка загруженного APK.</p>

<p align="center"><strong><a href="#download">Скачать</a></strong> &nbsp;·&nbsp; <a href="#features">Возможности</a> &nbsp;·&nbsp; <a href="#screenshots">Скриншоты</a> &nbsp;·&nbsp; <a href="#install-and-use">Установка и использование</a> &nbsp;·&nbsp; <a href="#development">Разработка</a></p>

> **Отказ от ответственности**: Код этого проекта распространяется по лицензии [GPL-3.0](../LICENSE). Сторонние приложения, представленные или загружаемые через этот проект, принадлежат их авторам; проект лишь предоставляет каталог. Удалите любое приложение, загруженное через этот проект, в течение 24 часов.

<a name="download"></a>

## Скачать

Поддерживается на **Android TV / Google TV (Android 8.0+)**.

| Я хочу... | Начните здесь |
| :--- | :--- |
| Получить APK для ТВ | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (новые версии проверяются в приложении: **Настройки → Проверить обновления**) |
| Собрать самому | См. [Разработка](#development): `gradle :app:assembleDebug` |
| Установить на ТВ | [Установка и использование](#install-and-use) · USB-накопитель · ADB |
| Добавить или исправить приложение | [Добавить приложение и требования к информации](#submit) · GitHub Issues |
| Исходный код и лицензия | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [GPL-3.0](../LICENSE) |

<a name="features"></a>

## Возможности

**Главный экран (Обзор)**: карусель «Выбор редакции» (влево/вправо) и полки: Выбор редакции, Топ-чарты, Медиа и развлечения, Лаунчеры и инструменты, Все приложения — сортировка по оценкам, свежести и полноте данных.

**Категории**: просмотр приложений по категориям — Системные инструменты, Лаунчеры, IPTV, Стриминг, Медиацентр, Видеоплееры, Браузеры для ТВ, Файловые менеджеры, Игры.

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

После загрузки проверяются размер файла и SHA-256 (если каталог его предоставляет), и пакет с ошибкой проверки не устанавливается. В каталоге есть открытые проекты и официальные приложения, для которых производитель публикует версию для Android TV на своём официальном сайте; на странице приложения видны источник данных (GitHub / F-Droid / Официальный сайт), лицензия и QR-код источника.
</details>

<details>
<summary>Смена языка интерфейса и проверка обновлений</summary>

Нажмите клавишу `MENU` пульта (или `M` на клавиатуре) на любом экране, чтобы открыть настройки: интерфейс доступен на English и 简体中文 и по умолчанию следует системному языку ТВ. «Проверить обновления» обращается к GitHub Releases.
</details>

<details>
<summary>Список приложений доступен офлайн?</summary>

При первом запуске каталог из APK импортируется в локальную базу данных. После этого обзор, поиск и страницы приложений работают без сети; соединение нужно только для иконок, скриншотов и APK.
</details>

<a name="submit"></a>

## Добавить приложение и требования к информации

TVAppStore включает публичные открытые Android-приложения и официальные приложения, для которых производитель публикует версию для Android TV на официальном сайте; все они должны реально работать на Android TV / Google TV. Помимо автоматического поиска, авторы могут сами отправить репозиторий на проверку.

### Официальные Android TV приложения с сайта производителя

Некоторые приложения не представлены в официальных магазинах TV-приложений, но производитель публикует APK для Android TV на своём сайте. Они отбираются в `catalog-builder/config/official_sites.yaml`: сборка извлекает реальные ссылки на APK с официальной страницы и проверяет Manifest каждого APK через HTTP Range-запросы.

- Имя пакета должно совпадать с конфигурацией; в Manifest должны быть `LEANBACK_LAUNCHER` и ТВ-признаки: `android.software.leanback`, необязательный тачскрин или баннер Android TV;
- Версия, minSdk/targetSdk, ABI, разрешения и размер файла берутся из реального APK и HTTP-ответов — без догадок и выдумок; SHA-256 остаётся пустым, если официальный сайт его не публикует;
- Раздельные APK для разных ABI объединяются в одну версию; число загрузок и другие статистики, которых нет на сайте, остаются пустыми, а не нулевыми;
- Каталог только ссылается на официальные URL загрузки и не размещает и не зеркалирует APK; если пакет уже есть из GitHub / F-Droid, существующая запись сохраняется.

На странице приложения источник данных для таких приложений отображается как «Официальный сайт».

### Добровольное добавление (GitHub Topic)

1. В репозитории GitHub откройте **About → Topics** и добавьте `tvappstore` (можно также добавить темы о ТВ: `android-tv`, `leanback`, `google-tv`).
2. Убедитесь, что репозиторий соответствует требованиям:
   - публичный, не архивирован и обновлялся за последние 3 года;
   - суммарное число загрузок APK-ресурсов в GitHub Releases не менее 100 (`downloads ≥ 100`);
   - в исходном `AndroidManifest.xml` или в Manifest внутри APK из Release есть хотя бы один ТВ-признак: точка входа `LEANBACK_LAUNCHER`, `<uses-feature android:name="android.software.leanback" .../>` или `android:banner`;
   - есть хотя бы один GitHub Release с ресурсами `.apk` (коммитить APK в исходники не нужно);
   - в репозитории должна быть указана открытая лицензия (LICENSE); каталог показывает лицензию SPDX, определённую GitHub, а при отсутствии — «не указана».
3. Сборщик каталога ищет `topic:tvappstore` с полной пагинацией, не завися от ключевых слов или позиции в поиске; репозиторий GitHub должен соответствовать порогу загрузок (суммарное число загрузок APK-ресурсов в GitHub Releases ≥ 100), чтобы пройти проверку и попасть в каталог. Добавление темы лишь ставит репозиторий в начало очереди проверки: имя пакета, версия, разрешения и ТВ-поддержка по-прежнему проверяются по реальному Manifest / APK, а репозитории без подходящего APK или ТВ-признаков не попадают в каталог.

### Требования к информации

Всё, что показывается в магазине, читается автоматически из репозитория и его Releases. Следуя этим правилам, вы избежите пропавших иконок, пустых скриншотов и пустого описания:

| Поле | Как читается и что указать |
| :--- | :--- |
| Название приложения | Берётся из имени репозитория GitHub (`-` и `_` заменяются пробелами, максимум 48 символов); лучше использовать краткое имя приложения как имя репозитория |
| Короткое описание | Description в About репозитория; используется в списках и результатах поиска |
| Вступление | Первые 3 абзаца обычного текста README (около 520 символов). Китайский и английский лучше оформить отдельно: `README.md` на английском и `README.zh.md` / `README.zh-CN.md` / `README_zh.md` и т. п. на китайском (китайский README никогда не используется как английский); `README_EN.md` / `README.en.md` также читаются как английский источник |
| Иконка | Рекомендуется `fastlane/metadata/android/en-US/images/icon.png`; подойдут и PNG/JPG/WebP с именем `icon` / `logo` / `ic_launcher` в дереве репозитория. Должна быть почти квадратной (соотношение сторон 0.8–1.25, сторона ≥ 96 px, рекомендуется 512×512); аватар GitHub не используется |
| Баннер / hero | Рекомендуется `fastlane/metadata/android/en-US/images/tvBanner.png`, `featureGraphic.png` (или `tvBanner/1.png`, `featureGraphic/1.png` в той же папке); также подходят картинки из README, в имени которых есть `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster`. Горизонтальная, ≥ 480×240 и соотношение сторон ≥ 1.25, лучше 16:9 (1920×1080 или 1280×720); при отсутствии берётся первый скриншот |
| Скриншоты для ТВ | Горизонтальные, ≥ 480×240 и соотношение сторон ≥ 1.05, показывается не более 6. Приоритет: `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png` (`phoneScreenshots/1.png`–`4.png` как запасной вариант), затем картинки из README (Markdown, HTML и относительные пути) и из папок `screenshots/`, `previews/`, `images/`, `docs/` и т. п. Имена с `tv` / `leanback` идут первыми, с `phone` / `tablet` — последними; значки, QR-коды, SVG и ссылки на видео игнорируются. Рекомендуется 16:9 |
| Категория | Назначается автоматически по имени репозитория, Description, Topics и ключевым словам README. Доступные категории: `media-center`, `video-player`, `streaming`, `iptv`, `launcher`, `browser`, `file-manager`, `games`, `system-tools`. Опишите тип приложения в About и добавьте подходящие Topics |
| Версии и APK | Читаются из GitHub Releases с ресурсами `.apk`, от новых к старым, хранится до 10 версий; имя версии — тег Release. Для APK, разделённых по ABI, укажите в имени файла `arm64-v8a`, `armeabi-v7a`, `x86_64` или `x86`; для универсального APK используйте `universal` / `all` / `fat` |
| Дата и загрузки | Дата обновления — время публикации самого нового Release с APK (если Release нет — последний push репозитория); загрузки — сумма загрузок записанных ресурсов GitHub Release; если у ресурса есть дайджест SHA-256, клиент проверит его после загрузки |
| Разрешения и пакет | Разрешения `uses-permission` и имя пакета читаются из Manifest (включая модули зависимостей или Manifest внутри APK); повторять их в README не нужно |

<a name="development"></a>

## Разработка

**Сборщик каталога (Python 3.12+)**: обнаружение, первичный отбор, анализ метаданных и APK, дедупликация, проверка и генерация нормализованного каталога.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # полный конвейер: discover -> analyze -> verify -> collect-assets -> build
python official_discovery.py  # allowlisted official-site discovery report
python official_site_apps.py --discover --dry-run  # verify official TV entries (drop --dry-run to write)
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
