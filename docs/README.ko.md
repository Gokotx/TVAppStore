<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <strong>한국어</strong> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="TVAppStore 홈: 편집장 추천 히어로 캐러셀과 앱 선반"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.0-0969da?style=flat" alt="버전 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-MIT-0969da?style=flat" alt="MIT 라이선스"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Android 8.0 이상 지원"></a>
</p>

<p align="center"><strong>TVAppStore는 Android TV / Google TV를 위한 오픈소스 앱 스토어입니다.</strong><br>오픈소스 TV 앱 583개 수록, 리모컨 중심 조작, 오프라인 카탈로그, 다운로드 검증 후 설치.</p>

<p align="center"><strong><a href="#download">다운로드</a></strong> &nbsp;·&nbsp; <a href="#features">기능</a> &nbsp;·&nbsp; <a href="#screenshots">스크린샷</a> &nbsp;·&nbsp; <a href="#install-and-use">설치 및 사용법</a> &nbsp;·&nbsp; <a href="#development">개발</a> &nbsp;·&nbsp; <a href="#project-layout">프로젝트 구조</a></p>

<a name="download"></a>

## 다운로드

현재 버전 **TVAppStore 0.2.0**, **Android TV / Google TV(Android 8.0+, minSdk 26)** 용입니다.

| 하고 싶은 일 | 여기서 시작하세요 |
| :--- | :--- |
| TV용 APK 받기 | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (아직 공식 릴리스 없음. 게시 후 앱 내「설정 → 업데이트 확인」에서도 발견됩니다) |
| 직접 빌드하기 | 아래 [개발](#development) 참고: `gradle :app:assembleDebug` |
| TV에 설치하기 | [설치 및 사용법](#install-and-use) · USB 드라이브 · ADB |
| 앱 항목 추가/수정 | [카탈로그 데이터](#project-layout) · `catalog-builder/` · GitHub Issues |
| 소스 코드와 라이선스 | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [MIT](../LICENSE) |

<a name="features"></a>

## 기능

**둘러보기 홈**: 편집 추천 히어로 캐러셀(좌/우 키로 전환)과 편집 추천, 인기 차트, 미디어 및 엔터테인먼트, 런처 및 도구, 모든 앱 선반. 평가, 최신성, 메타데이터 완성도로 종합 정렬합니다.

**카테고리**: 9개 카테고리, 앱 583개 — 시스템 도구 126, 런처 104, IPTV 103, 스트리밍 87, 미디어 센터 66, 동영상 플레이어 42, TV 브라우저 24, 파일 관리자 21, 게임 10.

**검색**: 중국어, 영어, 병음, 약어, 패키지 이름 지원. 예: `tv` 입력 시 TV 관련 앱 검색.

**앱 상세**: GitHub 스타와 다운로드 수, 카테고리, 패키지 크기 및 버전, 오픈소스 라이선스, 최근 업데이트 날짜, 실제 스크린샷 여러 장과 D-pad로 좌우 전환하는 전체화면 라이트박스, 앱 소개, 소스 QR 코드, 요청 권한 표시.

**다운로드 및 설치**: 중국 본토에서는 사용 가능한 미러를 자동 선택하고 HTTP Range 이어받기 지원. 다운로드 후 크기와 SHA-256을 검증한 뒤 시스템 설치 프로그램에 넘깁니다. Huawei Pure Mode, TCL, Skyworth, YunOS 등 타사 앱 설치를 제한하는 TV 펌웨어에 대한 맞춤 안내 제공.

**앱 업데이트**: GitHub Releases로 TVAppStore 자체 업데이트를 확인하고 다운로드, 검증, 설치합니다.

**TV 경험**: D-pad 포커스 이동 및 기억, 오프라인 우선 로컬 캐시, English 및 简体中文 UI(시스템 언어 자동 적용, 설정에서 변경 가능), 언제든 `MENU` / `M` 키로 설정 열기.

<a name="screenshots"></a>

## 스크린샷

아래 이미지는 앱의 **English UI** 실제 화면입니다.

<p align="center">
  <a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="49%" alt="둘러보기 홈"></a>
  <a href="screenshots/en/categories.jpg"><img src="screenshots/en/categories.jpg" width="49%" alt="카테고리"></a>
</p>
<p align="center"><sub>둘러보기: 편집 추천과 앱 선반</sub> &nbsp;&nbsp;&nbsp; <sub>카테고리: 카테고리별 필터</sub></p>

<p align="center">
  <a href="screenshots/en/search.jpg"><img src="screenshots/en/search.jpg" width="49%" alt="검색"></a>
  <a href="screenshots/en/detail-top.jpg"><img src="screenshots/en/detail-top.jpg" width="49%" alt="앱 상세"></a>
</p>
<p align="center"><sub>검색: 중국어 / 영어 / 병음 / 약어 / 패키지명</sub> &nbsp;&nbsp;&nbsp; <sub>상세: 스타, 다운로드, 라이선스, 업데이트일</sub></p>

<p align="center">
  <a href="screenshots/en/detail-preview.jpg"><img src="screenshots/en/detail-preview.jpg" width="49%" alt="미리보기, 소개, 권한"></a>
  <a href="screenshots/en/lightbox.jpg"><img src="screenshots/en/lightbox.jpg" width="49%" alt="스크린샷 라이트박스"></a>
</p>
<p align="center"><sub>미리보기, 앱 소개, 요청 권한</sub> &nbsp;&nbsp;&nbsp; <sub>라이트박스: D-pad 좌우 전환</sub></p>

<p align="center">
  <a href="screenshots/en/settings.jpg"><img src="screenshots/en/settings.jpg" width="49%" alt="설정"></a>
  <a href="screenshots/en/update.jpg"><img src="screenshots/en/update.jpg" width="49%" alt="소프트웨어 업데이트"></a>
</p>
<p align="center"><sub>설정: 언어와 버전 정보</sub> &nbsp;&nbsp;&nbsp; <sub>소프트웨어 업데이트: GitHub Releases 확인</sub></p>

[简体中文截图](../README.md#截图) · [日本語スクリーンショット](README.ja.md#スクリーンショット)

> 앱 UI는 현재 **English**와 **简体中文**만 제공됩니다.

<a name="install-and-use"></a>

## 설치 및 사용법

<details>
<summary>USB 드라이브로 설치하기</summary>

빌드한 APK(또는 Releases에서 다운로드한 APK)를 USB 드라이브에 복사해 TV에 꽂고 TV 기본 파일 관리자로 열어 시스템 안내에 따라 설치를 허용하세요. 설치 후 앱 목록에 TVAppStore가 나타납니다.
</details>

<details>
<summary>ADB로 설치하기</summary>

TV에서 개발자 모드와 USB 디버깅을 켠 뒤 컴퓨터 터미널에서 실행하세요:

```bash
adb connect <TV IP>:5555
adb install -r TVAppStore.apk
adb shell monkey -p com.tvappstore.tv -c android.intent.category.LEANBACK_LAUNCHER 1
```

저장소의 `scripts/start-tv-emulator.ps1`은 Android TV 에뮬레이터를 실행하고 디버그 빌드를 설치해 컴퓨터에서 먼저試해볼 수 있습니다.
</details>

<details>
<summary>첫 설치 시 "출처 알 수 없음" 안내</summary>

TVAppStore는 시스템 설치 프로그램을 사용하므로 알 수 없는 앱 설치 허용이 필요합니다. 안내에 따라 TVAppStore에 대해 허용한 뒤 돌아오면 설치가 계속됩니다. Huawei/Honor(Pure Mode, 향상된 보호), TCL/FFALCON, Skyworth/Coocaa, YunOS 박스에서는 맞춤 해제 안내가 표시됩니다.
</details>

<details>
<summary>중국 본토에서 왜 조금 기다려야 하나요?</summary>

GitHub와 F-Droid는 중국 본토에서 속도 제한되거나 직접 연결이 자주 안 됩니다. TVAppStore는 시작 후 백그라운드에서 사용 가능한 미러를探测하고 가장 빠른 미러로 아이콘과 스크린샷을 불러옵니다. APK 다운로드도 미러와 이어받기를 지원합니다. 미러 대역폭은 제한적이므로 상세 페이지의 첫 미리보기는 몇 초가 걸릴 수 있습니다.
</details>

<details>
<summary>다운로드가 안전한가요? 검증되나요?</summary>

다운로드 후 파일 크기와 SHA-256(카탈로그에 제공된 경우)을 검증하며, 실패한 패키지는 설치되지 않습니다. 오픈소스 앱만 수록하고 상세 페이지에서 데이터 출처(GitHub / F-Droid), 라이선스, 소스 QR 코드를 볼 수 있습니다.
</details>

<details>
<summary>UI 언어 변경과 업데이트 확인</summary>

모든 화면에서 리모컨 `MENU` 키(키보드 `M`)를 누르면 설정이 열립니다. UI 언어는 English와 简体中文을 지원하며 기본값은 TV 시스템 언어를 따릅니다. "업데이트 확인"은 GitHub Releases에서 TVAppStore 새 버전을 확인합니다.
</details>

<details>
<summary>앱 목록은 오프라인 데이터인가요?</summary>

첫 실행 시 APK에 포함된 카탈로그가 로컬 데이터베이스로 가져와집니다. 이후 둘러보기, 검색, 상세 페이지는 네트워크 없이 동작하고 아이콘, 스크린샷, APK만 연결이 필요합니다.
</details>

<a name="development"></a>

## 개발

**카탈로그 빌더(Python 3.12+)**: 탐색, 선별, 메타데이터 및 APK 분석, 중복 제거, 검증, 표준 카탈로그 생성.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 전체 파이프라인: discover -> analyze -> verify -> collect-assets -> build
python -m unittest discover -s tests -v
```

**TV 앱(Kotlin + Jetpack Compose for TV)**:

```powershell
cd android-app
gradle :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

JDK 17, Android SDK 35, Gradle 8.11이 필요합니다. CI는 [.github/workflows](../.github/workflows)에 있으며 `build-and-publish.yml`은 단위 테스트와 카탈로그 스키마 검증을, `discover-incremental.yml`은 새 앱 증분 탐색을 담당합니다.

자세한 설계 문서: [아키텍처와 데이터 흐름](ARCHITECTURE.md) · [Python ↔ Schema ↔ Kotlin 필드 매핑](DATA_MODEL_MAPPING.md) · [ADR 001](ADR/001-core-architecture.md)

<a name="project-layout"></a>

## 프로젝트 구조

TVAppStore는 독립적으로 협력하는 두 부분으로 구성됩니다:

- **`catalog-builder/`**(Python 3.12+): 자동 탐색, 선별, 메타데이터 및 APK 분석, TV 호환성 점수, 중복 제거, 수동 검토, 표준 카탈로그 생성, 스키마 검증, 카탈로그 서명.
- **`android-app/`**(Kotlin + Jetpack Compose for TV): 로컬 우선, 캐시 우선, 오프라인 친화, D-pad 리모컨 우선 TV 앱 스토어 클라이언트.

```text
TVAppStore/
├── android-app/              # Android TV 클라이언트 (Kotlin + Compose for TV)
├── catalog-builder/          # Python 카탈로그 빌더 및 탐색 엔진
│   ├── discovery/            # 데이터 소스 어댑터 (GitHub / F-Droid / ...)
│   ├── analyzer/             # 선별, APK/Manifest/하드웨어 및 TV 호환성 분석
│   ├── metadata/             # README / 릴리스 파싱, 이미지 수집 및 분류기
│   ├── scoring/              # TV 호환성 점수 엔진
│   ├── deduplication/        # 다중 소스 중복 제거
│   ├── verification/         # APK 및 출처 신뢰 검증
│   ├── storage/              # SQLite 데이터베이스와 마이그레이션
│   ├── generator/            # 카탈로그 생성, 검증 및 에셋 최적화
│   ├── config/               # keywords / categories / sources / scoring 설정
│   └── tests/                # 단위 테스트 및 계약 테스트
├── schema/
│   └── catalog.schema.json   # Python과 Kotlin이 공유하는 단일 카탈로그 계약
├── docs/                     # 아키텍처 문서, 필드 매핑, ADR 및 다국어 README
├── scripts/                  # 에뮬레이터 등 로컬 개발 스크립트
└── .github/workflows/        # 카탈로그 빌드 및 증분 탐색 CI
```

현재 카탈로그: 앱 583개(GitHub 567, F-Droid 22), 스크린샷 2,250장, 스타 합계 732,734, 다운로드 합계 35,623,152.

<a name="license"></a>

## 라이선스 및 크레딧

본 프로젝트는 [MIT 라이선스](../LICENSE)를 따릅니다. 카탈로그의 모든 앱은 오픈소스 프로젝트이며 저작권과 라이선스는 각 저자에게 있습니다. TVAppStore는 탐색, 정리, 설치만 수행하며 어떤 앱 내용도 수정하지 않습니다. [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv), [SmartTube](https://github.com/yuliskov/SmartTube), [Moonlight](https://github.com/moonlight-stream), [HaloTV](https://github.com/Null9797/halo-tv) 등 오픈소스 프로젝트와 F-Droid 메타데이터에 감사드립니다.

피드백과 이슈: [GitHub Issues](https://github.com/Gokotx/TVAppStore/issues)