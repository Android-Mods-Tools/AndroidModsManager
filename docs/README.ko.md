# Android Mods Manager

[日本語](../README.md) · [English](../README.en.md) · 한국어 · [简体中文](README.zh-CN.md) · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · [Español](README.es.md)

Android Mods Tools의 앱을 한 화면에서 검색, 설치 및 업데이트할 수 있는 Android 관리 앱입니다.

- **요구 사항** — Android 15(API 35) 이상, ARM64(`arm64-v8a`) 전용입니다. 일반 사용에는 root나 Vector가 필요하지 않습니다.
- **다운로드** — [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases)에서 APK를 받을 수 있습니다.

## 공개 카탈로그

앱 실행 중에 [공개 카탈로그](../catalog/apps.json)를 새로고침할 수 있습니다. 빌드 시 동일한 파일에서 생성한 카탈로그가 APK에 함께 포함되어 있으므로 오프라인에서도 앱 목록을 둘러볼 수 있습니다.

현재 등록된 앱은 다음 9개입니다.

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## 주요 기능

- **검색** — 앱 이름, 설명 또는 패키지 이름으로 검색하고 설치됨·미설치 상태로 필터링할 수 있습니다.
- **릴리스 확인** — 공개 GitHub 릴리스를 비인증 시 최대 4개, 선택 사항인 GitHub 개인 액세스 토큰으로 인증 시 최대 6개까지 병렬로 확인합니다. ETag로 변경 여부를 확인하고 HTTP 304 응답 시 캐시된 데이터를 재사용하며, 요청 한도(레이트 리밋)에 맞춰 재시도 시점을 조정합니다.
- **업데이트** — **업데이트** 탭에서 업데이트를 한꺼번에 다운로드하고 준비된 APK를 순서대로 설치할 수 있습니다. **설정**의 **프리뷰 릴리스 포함** 옵션으로 프리릴리스를 업데이트 후보에 포함할지 선택할 수 있습니다.
- **APK 검증** — 설치 전에 다운로드한 APK의 패키지 이름, 서명 인증서, SHA-256 해시, 버전, 기기의 Android 버전과의 호환성(`minSdk`)을 확인합니다. 디버그 가능(debuggable) APK와 테스트 전용(test-only) APK는 거부합니다.
- **이전 앱에서 마이그레이션** — 패키지 이름이 변경된 마이그레이션 대상 앱의 경우, 이전 패키지가 감지되면 앱 세부 정보 화면에 마이그레이션 안내를 표시합니다.
- **화면 테마 및 언어** — Material 3 라이트/다크 테마를 지원하며 지원하는 10개 언어 중에서 자유롭게 전환할 수 있습니다.
- **라이선스** — **설정 → 라이선스**에서 구성 요소 목록을 검색하고 각 항목의 라이선스 전문과 저작권 고지를 확인할 수 있습니다.

## 설치 프로그램 선택

**설정 → 설치 프로그램**에서 Android 기본 설치 프로그램(기본값), Shizuku, root, Sui 또는 서드파티 APK 설치 프로그램을 선택할 수 있습니다. 서드파티 설치 프로그램의 경우 특정 앱을 지정하거나 매번 선택하도록 설정할 수 있습니다.

- Shizuku와 Sui는 감지된 경우에만 선택지에 표시됩니다. 이미 선택해 둔 항목이 더 이상 감지되지 않으면 “사용 불가”로 표시됩니다.
- root, Shizuku 또는 Sui를 선택하면 즉시 권한을 확인하며, 접근이 허용된 경우에만 설정을 저장합니다.

## 지원 언어

다음 10개 언어를 지원합니다.

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

앱 내 언어 선택기(시스템 언어 + 10개 언어)와 Android 13 이상 OS의 앱별 언어 설정(`locales_config.xml`) 양쪽 모두에서 표시 언어를 변경할 수 있습니다.

## 릴리스 빌드

릴리스 빌드에서는 R8로 코드를 최적화(`minifyEnabled`)하고 사용하지 않는 리소스를 제거(`shrinkResources`)합니다. 또한 대상 ABI를 `arm64-v8a`로, 언어 리소스를 지원하는 10개 언어로 제한하고 불필요한 빌드 정보와 라이브러리 메타데이터를 제외해 APK 크기를 줄였습니다.

[빌드 및 서명 안내](releasing.md) · [MIT License](../LICENSE)

## 개발 후원하기

이 프로젝트가 도움이 되었다면 [GitHub Sponsors](https://github.com/sponsors/ryuya0124)를 통해 개발을 후원해 주세요.

[![개발 후원하기](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
