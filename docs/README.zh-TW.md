# Android Mods Manager

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · [简体中文](README.zh-CN.md) · 繁體中文 · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · [Español](README.es.md)

Android Mods Manager 是一款 Android 管理工具，讓您在單一畫面中搜尋、安裝與更新 Android Mods Tools 的所有應用程式。

- **系統需求** — 僅支援 Android 15（API 35）以上版本與 ARM64（`arm64-v8a`）裝置。一般使用不需要 root 或 Vector。
- **下載** — 請至 [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases) 取得 APK。

## 公開目錄

您可以在應用程式執行期間重新整理[公開目錄](../catalog/apps.json)。建置時已從同一檔案產生目錄副本並內嵌於 APK 中，即使處於離線狀態也能瀏覽應用程式清單。

目前收錄的應用程式共 9 款：

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## 主要功能

- **搜尋** — 支援以應用程式名稱、說明或套件名稱搜尋，並可依已安裝或未安裝狀態篩選。
- **發佈版本檢查** — 並行檢查公開的 GitHub 發佈版本：未驗證時最多同時檢查 4 項，設定選填的 GitHub 個人存取權杖後最多同時檢查 6 項。透過 ETag 判斷是否有更新，收到 HTTP 304 回應時重複使用快取資料，並依請求上限調整重試時機。
- **更新** — 在**更新**分頁中可一次下載所有更新，並依序安裝已就緒的 APK。您可以在**設定**中透過**包含預覽版更新**決定是否將預先發佈版本納入更新候選項目。
- **APK 驗證** — 安裝前會檢查所下載 APK 的套件名稱、簽章憑證、SHA-256 雜湊值、版本，以及與裝置 Android 版本的相容性（`minSdk`），並拒絕可偵錯（debuggable）與僅供測試（test-only）的 APK。
- **舊版移轉** — 對於更改過套件名稱的支援應用程式，偵測到舊版套件時會在應用程式詳細資訊頁面顯示移轉說明。
- **外觀與語言** — 採用 Material 3 介面，支援淺色與深色主題，並可在全部 10 種支援語言之間切換。
- **授權條款** — 在**設定 → 授權條款**中可搜尋元件清單，並開啟各項目檢視授權條款全文與著作權聲明。

## 選擇安裝程式

在**設定 → 安裝程式**中，可選擇 Android 預設安裝程式、Shizuku、root、Sui 或第三方 APK 安裝程式。選擇第三方安裝程式時，可指定特定應用程式或於每次安裝時選擇。

- Shizuku 與 Sui 僅在偵測到時才會顯示於選項中；若原本已選取的安裝程式不再被偵測到，仍會顯示為「無法使用」。
- 選取 root、Shizuku 或 Sui 時會立即檢查權限，僅在取得授權後才會儲存設定。

## 支援語言

本應用程式支援以下 10 種語言：

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

您可以從應用程式內的語言選擇器（跟隨系統語言加上全部 10 種語言），或透過 Android 13 以上系統的「應用程式語言」設定（`locales_config.xml`）切換顯示語言。

## 正式版建置

正式版建置使用 R8 進行程式碼最佳化（`minifyEnabled`）並移除未使用的資源（`shrinkResources`）。此外，目標 ABI 僅限定為 `arm64-v8a`，語言資源僅保留上述 10 種支援語言，並排除不必要的建置資訊與函式庫中繼資料，以維持精簡的 APK 檔案大小。

[建置與簽章指南](releasing.md) · [MIT License](../LICENSE)

## 支持開發

如果這個專案對你有幫助，歡迎透過 [GitHub Sponsors](https://github.com/sponsors/ryuya0124) 支持我的開發工作。

[![支持開發](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
