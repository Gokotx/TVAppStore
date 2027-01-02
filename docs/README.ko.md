<p align="center"><a href="../README.md">简体中文</a> &nbsp;·&nbsp; <a href="README.en.md">English</a> &nbsp;·&nbsp; <a href="README.zh-TW.md">繁體中文</a> &nbsp;·&nbsp; <a href="README.ja.md">日本語</a> &nbsp;·&nbsp; <strong>한국어</strong> &nbsp;·&nbsp; <a href="README.es.md">Español</a> &nbsp;·&nbsp; <a href="README.pt-BR.md">Português (BR)</a> &nbsp;·&nbsp; <a href="README.ru.md">Русский</a></p>

<p align="center"><a href="screenshots/en/home.jpg"><img src="screenshots/en/home.jpg" width="100%" alt="TVAppStore 홈: 편집장 추천 히어로 캐러셀과 앱 선반"></a></p>

<p align="center">
  <a href="https://github.com/Gokotx/TVAppStore/releases/latest"><img src="https://img.shields.io/badge/version-0.2.0-0969da?style=flat" alt="버전 0.2.0"></a>
  <a href="https://github.com/Gokotx/TVAppStore/stargazers"><img src="https://img.shields.io/github/stars/Gokotx/TVAppStore?style=flat&amp;label=Stars&amp;color=bf8700&amp;cacheSeconds=3600" alt="GitHub Stars"></a>
  <a href="../LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0969da?style=flat" alt="GPL-3.0 라이선스"></a>
  <a href="../android-app/app/build.gradle.kts"><img src="https://img.shields.io/badge/Android-8.0%2B-087e9f?style=flat" alt="Android 8.0 이상 지원"></a>
</p>

<p align="center"><strong>TVAppStore는 Android TV / Google TV를 위한 오픈소스 앱 스토어입니다.</strong><br>TV에 맞게 조정된 GitHub 오픈소스 앱을 자동으로 수집해 TV에서 바로 다운로드해 사용할 수 있습니다. 리모컨 중심 조작, 오프라인 카탈로그, 다운로드 검증 후 설치.</p>

<p align="center"><strong><a href="#download">다운로드</a></strong> &nbsp;·&nbsp; <a href="#features">기능</a> &nbsp;·&nbsp; <a href="#screenshots">스크린샷</a> &nbsp;·&nbsp; <a href="#install-and-use">설치 및 사용법</a> &nbsp;·&nbsp; <a href="#development">개발</a></p>

> **면책 조항**: 이 프로젝트의 코드는 [GPL-3.0](../LICENSE) 라이선스로 제공됩니다. 이 프로젝트에서 소개하거나 다운로드하는 서드파티 앱의 저작권은 각 작성자에게 있으며, 이 프로젝트는 색인만 제공합니다. 이 프로젝트를 통해 다운로드한 앱은 다운로드 후 24시간 이내에 삭제하세요.

<a name="download"></a>

## 다운로드

**Android TV / Google TV(Android 8.0+)** 에서 사용할 수 있습니다.

| 하고 싶은 일 | 여기서 시작하세요 |
| :--- | :--- |
| TV용 APK 받기 | [GitHub Releases](https://github.com/Gokotx/TVAppStore/releases/latest) (앱 내「설정 → 업데이트 확인」에서 새 버전을 자동으로 확인합니다) |
| 직접 빌드하기 | 아래 [개발](#development) 참고: `gradle :app:assembleDebug` |
| TV에 설치하기 | [설치 및 사용법](#install-and-use) · USB 드라이브 · ADB |
| 앱 항목 추가/수정 | [앱 등록 요청 및 정보 가이드](#submit) · GitHub Issues |
| 소스 코드와 라이선스 | [android-app](../android-app) · [catalog-builder](../catalog-builder) · [GPL-3.0](../LICENSE) |

<a name="features"></a>

## 기능

**둘러보기 홈**: 편집 추천 히어로 캐러셀(좌/우 키로 전환)과 편집 추천, 인기 차트, 미디어 및 엔터테인먼트, 런처 및 도구, 모든 앱 선반. 평가, 최신성, 메타데이터 완성도로 종합 정렬합니다.

**카테고리**: 시스템 도구, 런처, IPTV, 스트리밍, 미디어 센터, 동영상 플레이어, TV 브라우저, 파일 관리자, 게임 카테고리로 앱을 찾아볼 수 있습니다.

**검색**: 중국어, 영어, 병음, 약어, 패키지 이름 지원. 예: `tv` 입력 시 TV 관련 앱 검색. 검색 화면에는 Apple TV 스타일 알파벳 키보드와 병음 대체 입력을 제공합니다.

**앱 상세**: GitHub 스타와 다운로드 수, 카테고리, 패키지 크기 및 버전, 오픈소스 라이선스, 최근 업데이트 날짜, 실제 스크린샷 여러 장과 D-pad로 좌우 전환하는 전체화면 라이트박스, 앱 소개, 소스 QR 코드, 요청 권한 표시.

**설치됨**: 새 "설치됨" 탭에서 기기 내 앱을 나열하고 실행, 삭제, 업데이트를 지원합니다. 탭에 들어가면 자동 새로고침하며 시스템 설정 같은 시스템 항목을 필터링하고 캐시를 유지합니다. "QR로 설치"로 푸시해 설치한 앱은 원본 페이지, APK URL, 버전, 서명을 기록하고 백그라운드에서 원본 페이지를 다시 분석해 새 버전을 확인합니다.

**QR로 설치**: 설정 화면의 "QR로 설치"에서 LAN용 QR 코드와 H5 푸시 페이지를 표시합니다. 휴대폰으로 스캔한 뒤 페이지에서 자동 감지된 APK 링크나 후보 패키지를 확인해 TV로 푸시할 수 있습니다. 취소 후 다시 시도할 수 있으며, H5 페이지는 Apple 스타일 모달과 확대/가로 스크롤 잠금을 적용합니다.

**다운로드 및 설치**: 중국 본토에서는 사용 가능한 미러를 자동 선택하고 HTTP Range 이어받기 지원. 다운로드 후 크기와 SHA-256을 검증한 뒤 시스템 설치 프로그램에 넘깁니다. Huawei Pure Mode, TCL, Skyworth, YunOS 등 타사 앱 설치를 제한하는 TV 펌웨어에 대한 맞춤 안내 제공. 설치 결과를 엄격히 검증해 취소되거나 제조사 설치 프로그램이 중단된 경우 성공으로 잘못 보고하지 않으며 같은 버전 재설치도 지원합니다. 앱에서 다운로드하거나 푸시한 APK는 설치 후 또는 사용자가 취소하면 자동으로 정리됩니다.

**앱 업데이트**: GitHub Releases로 TVAppStore 자체 업데이트를 확인하고 다운로드, 검증, 설치합니다. 링크로 푸시해 설치한 앱도 "설치됨" 탭에서 백그라운드로 새 버전을 확인합니다.

**TV 경험**: D-pad 포커스 이동 및 기억, 오프라인 우선 로컬 캐시, English 및 简体中文 UI(시스템 언어 자동 적용, 설정에서 변경 가능), 언제든 `MENU` / `M` 키 또는 각 탭 오른쪽 위의 설정 버튼으로 설정 열기. 외관은 다크 / 라이트 / 자동을 지원합니다.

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

<p align="center">
  <a href="screenshots/en/scan-install.jpg"><img src="screenshots/en/scan-install.jpg" width="49%" alt="QR로 설치"></a>
  <a href="screenshots/en/scan-install-phone.jpg"><img src="screenshots/en/scan-install-phone.jpg" width="49%" alt="휴대폰 QR 설치 페이지"></a>
</p>
<p align="center"><sub>QR로 설치: TV의 로컬 네트워크 QR 코드</sub> &nbsp;&nbsp;&nbsp; <sub>휴대폰 H5: APK 업로드 또는 링크 붙여넣기 후 패키지를 선택해 TV로 전송</sub></p>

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

다운로드 후 파일 크기와 SHA-256(카탈로그에 제공된 경우)을 검증하며, 실패한 패키지는 설치되지 않습니다. 오픈소스 앱과 함께 공식 웹사이트에서 Android TV 버전을 배포하는 공식 앱도 수록하며, 상세 페이지에서 데이터 출처(GitHub / F-Droid / 공식 사이트), 라이선스, 소스 QR 코드를 볼 수 있습니다.
</details>

<details>
<summary>UI 언어 변경과 업데이트 확인</summary>

모든 화면에서 리모컨 `MENU` 키(키보드 `M`) 또는 각 탭 오른쪽 위의 설정 버튼을 누르면 설정이 열립니다. UI 언어는 English와 简体中文을 지원하며 기본값은 TV 시스템 언어를 따릅니다. 외관은 다크, 라이트, 자동 중 선택할 수 있고 "업데이트 확인"은 GitHub Releases에서 TVAppStore 새 버전을 확인합니다.
</details>

<details>
<summary>휴대폰 QR 코드로 TV에 앱을 설치하려면?</summary>

TV와 휴대폰을 같은 LAN에 연결하고 설정 → 오른쪽 위 "QR로 설치"를 연 뒤 TV에 표시된 QR 코드를 휴대폰으로 스캔해 H5 푸시 페이지를 엽니다. 페이지가 현재 링크의 APK를 자동으로 감지하거나 후보 패키지를 나열하면 확인해서 TV로 푸시해 설치합니다. 취소하거나 실패한 뒤에도 다시 시도할 수 있으며 푸시 기록은 "설치됨" 탭에 남습니다.
</details>

<details>
<summary>설치된 앱은 어떻게 관리하고, 받은 APK는 어디로 가나요?</summary>

"설치됨" 탭은 들어갈 때 자동으로 새로고침하며 실행, 삭제, 업데이트 안내를 지원하고 시스템 설정 같은 시스템 항목을 필터링합니다. QR로 푸시해 설치한 앱은 원본 페이지를 기록하고 백그라운드에서 새 버전을 확인합니다. 앱에서 다운로드하거나 푸시한 APK는 설치 후 또는 사용자가 취소하면 자동으로 삭제되어 내부 캐시나 Downloads에 파일을 남기지 않습니다.
</details>

<details>
<summary>앱 목록은 오프라인 데이터인가요?</summary>

첫 실행 시 APK에 포함된 카탈로그가 로컬 데이터베이스로 가져와집니다. 이후 둘러보기, 검색, 상세 페이지는 네트워크 없이 동작하고 아이콘, 스크린샷, APK만 연결이 필요합니다.
</details>

<a name="submit"></a>

## 앱 등록 요청 및 정보 가이드

TVAppStore는 공개된 오픈소스 Android 앱과 공식 웹사이트에서 Android TV 버전을 배포하는 공식 앱을 수록하며, 모두 Android TV / Google TV에서 실제로 실행되어야 합니다. 자동 탐색 외에도 프로젝트 작성자가 저장소를 크롤링 대기열에 직접 넣을 수 있습니다.

### 공식 웹사이트 Android TV 앱

공식 TV 앱 스토어에는 없지만 제조사가 공식 웹사이트에서 Android TV APK를 배포하는 앱은 `catalog-builder/config/official_sites.yaml`에서 직접 검토해 수록합니다. 빌드는 공식 페이지에서 실제 APK 링크를 추출하고 HTTP Range로 APK Manifest를 검증합니다.

- 패키지 이름은 설정과 일치해야 하며, Manifest에 `LEANBACK_LAUNCHER`와 `android.software.leanback`, 터치스크린 비필수, TV 배너 등 TV 근거가 있어야 합니다;
- 버전, minSdk/targetSdk, ABI, 권한, 파일 크기는 모두 실제 APK와 HTTP 응답에서 가져오며 추측하거나 꾸며내지 않습니다. 공식 사이트가 체크섬을 제공하지 않으면 SHA-256은 비워 둡니다;
- ABI별 분할 APK는 한 버전의 여러 다운로드 항목으로 묶습니다. 사이트가 제공하지 않는 다운로드 수 등은 0이 아닌 빈 값으로 유지합니다;
- 카탈로그는 공식 다운로드 URL만 색인하며 APK를 호스팅하거나 미러하지 않습니다. 같은 패키지가 GitHub / F-Droid에 이미 있으면 기존 출처 항목을 유지합니다.

공식 앱 상세 페이지의 데이터 출처에는 "공식 사이트"가 표시됩니다.

### 등록 요청 (GitHub Topic)

1. GitHub 저장소의 **About → Topics**에 `tvappstore`를 추가하세요 (`android-tv`, `leanback`, `google-tv` 등 TV 관련 Topic을 함께 추가해도 됩니다).
2. 저장소가 다음 조건을 충족하는지 확인하세요:
   - 공개 저장소이며 보관(archived)되지 않았고 최근 3년 이내에 업데이트됨;
   - GitHub Releases의 APK 자산 누적 다운로드 수 100회 이상 (`downloads ≥ 100`);
   - 소스 `AndroidManifest.xml` 또는 Release APK 내부 Manifest에 다음 TV 선언 중 하나 이상이 포함됨: `LEANBACK_LAUNCHER` 진입점, `<uses-feature android:name="android.software.leanback" .../>`, `android:banner`;
   - `.apk` 자산이 포함된 GitHub Release가 하나 이상 있음 (APK를 소스 저장소에 커밋할 필요는 없습니다);
   - 오픈소스 라이선스(LICENSE)를 명시해야 합니다. 카탈로그는 GitHub가 인식한 SPDX 라이선스를 표시하며, 인식하지 못하면 "미선언"으로 표시합니다.
3. 카탈로그 빌더는 `topic:tvappstore`를 모든 페이지까지 검색하며 키워드 일치나 검색 순위에 의존하지 않습니다. 모든 GitHub 저장소는 다운로드 기준(GitHub Releases APK 자산 누적 다운로드 수 ≥ 100)을 충족해야 검증 후 수록됩니다. Topic 추가는 검증 대기열 우선 등록일 뿐이며, 패키지 이름·버전·권한·TV 지원 여부는 실제 Manifest / APK로 검증됩니다. 검증을 통과하지 못하거나 사용 가능한 APK가 없는 저장소는 수록되지 않습니다.

### 정보 가이드

스토어에 표시되는 모든 정보는 저장소와 Release에서 자동으로 읽습니다. 아래 규칙을 따르면 아이콘 누락, 빈 스크린샷, 빈 소개를 피할 수 있습니다:

| 표시 항목 | 읽는 방식과 요구사항 |
| :--- | :--- |
| 앱 이름 | GitHub 저장소 이름을 사용 (`-`, `_`는 공백으로 변환, 최대 48자). 저장소 이름을 짧은 앱 이름으로 하는 것이 좋습니다 |
| 한 줄 소개 | 저장소 About의 Description. 목록과 검색 결과에 사용 |
| 앱 소개 | README 앞부분의 일반 텍스트 최대 3개 문단(약 520자). 중국어와 영어를 따로 제공할 수 있습니다: `README.md`는 영어, `README.zh.md` / `README.zh-CN.md` / `README_zh.md` 등은 중국어(중국어 README는 영어로 취급되지 않음), `README_EN.md` / `README.en.md`도 영어 소스로 읽습니다 |
| 아이콘 | 권장: `fastlane/metadata/android/en-US/images/icon.png`; 저장소 트리의 `icon` / `logo` / `ic_launcher` 이름의 PNG/JPG/WebP도 가능. 정사각형에 가까워야 함(가로세로 비율 0.8–1.25, 한 변 96 px 이상, 512×512 권장). GitHub 아바타는 사용하지 않습니다 |
| 배너 / 히어로 | 권장: `fastlane/metadata/android/en-US/images/tvBanner.png`, `featureGraphic.png` (같은 폴더의 `tvBanner/1.png`, `featureGraphic/1.png`도 가능). README에서 참조한 파일 이름에 `banner` / `feature` / `cover` / `hero` / `header` / `backdrop` / `promo` / `poster`가 들어간 이미지도 대상. 가로형 480×240 이상, 가로세로 비율 1.25 이상, 16:9(1920×1080 또는 1280×720) 권장. 없으면 첫 스크린샷을 사용 |
| TV 스크린샷 | 가로형 480×240 이상, 가로세로 비율 1.05 이상, 최대 6장 표시. 우선순위: `fastlane/metadata/android/en-US/images/tvScreenshots/1.png`–`4.png` (`phoneScreenshots/1.png`–`4.png` 대체), 다음으로 README 이미지(Markdown, HTML, 상대 경로 지원)와 `screenshots/`, `previews/`, `images/`, `docs/` 등의 폴더 이미지. 이름에 `tv` / `leanback`이 있으면 우선, `phone` / `tablet`은 뒤로. 배지, QR 코드, SVG, 동영상 링크는 무시. 16:9 권장 |
| 카테고리 | 저장소 이름, Description, Topics, README 키워드로 자동 분류. 선택 가능: `media-center`, `video-player`, `streaming`, `iptv`, `launcher`, `browser`, `file-manager`, `games`, `system-tools`. About에 앱 종류를 적고 관련 Topic을 추가하세요 |
| 버전 및 APK | `.apk` 자산이 있는 GitHub Release를 최신순으로 최대 10개 읽으며 버전 이름은 Release Tag입니다. ABI별 APK는 파일 이름에 `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`을 포함하고, 범용 APK는 `universal` / `all` / `fat`으로 작성하세요 |
| 업데이트 날짜 및 다운로드 수 | 업데이트 날짜는 APK가 포함된 최신 Release의 게시 시각(Release가 없으면 저장소 마지막 push 시각), 다운로드 수는 수록된 각 버전 GitHub Release 자산 다운로드 수의 합계입니다. SHA-256 다이제스트가 있는 자산은 다운로드 후 검증합니다 |
| 권한 및 패키지 이름 | Manifest(의존 모듈 및 APK 내부 Manifest 포함)에서 `uses-permission`과 패키지 이름을 자동으로 읽으므로 README에 중복 작성할 필요가 없습니다 |

<a name="development"></a>

## 개발

**카탈로그 빌더(Python 3.12+)**: 탐색, 선별, 메타데이터 및 APK 분석, 중복 제거, 검증, 표준 카탈로그 생성.

```powershell
cd catalog-builder
pip install -r requirements.txt
python main.py init-db
python main.py run            # 전체 파이프라인: discover -> analyze -> verify -> collect-assets -> build
python official_discovery.py  # allowlisted official-site discovery report
python official_site_apps.py --discover --dry-run  # verify official TV entries (drop --dry-run to write)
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
