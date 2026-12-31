# Android Mods Manager

[日本語](../README.md) · [English](../README.en.md) · [한국어](README.ko.md) · 简体中文 · [繁體中文](README.zh-TW.md) · [Русский](README.ru.md) · [Português (Brasil)](README.pt-BR.md) · [Bahasa Indonesia](README.id.md) · [Türkçe](README.tr.md) · [Español](README.es.md)

Android Mods Manager 是一款面向 Android 的管理应用，可在同一界面中搜索、安装和更新 Android Mods Tools 旗下的所有应用。

- **运行环境** — 仅支持 Android 15（API 35）及以上版本与 ARM64（`arm64-v8a`）架构。日常使用无需 root 或 Vector。
- **下载** — 可在 [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases) 获取 APK。

## 公开目录

应用运行期间可随时刷新[公开目录](../catalog/apps.json)。由于构建时会将同一文件生成的目录副本内置到 APK 中，因此离线状态下也能浏览应用列表。

当前收录的应用共 9 款：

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

- **搜索** — 支持按应用名称、简介或包名搜索，并可按“已安装 / 未安装”状态筛选。
- **发布检查** — 并发检查公开的 GitHub 发布版本：未认证时最多同时检查 4 个，配置可选的 GitHub 个人访问令牌后最多同时检查 6 个。通过 ETag 检查变更，收到 HTTP 304 响应时复用缓存数据，并根据速率限制自动调整重试时机。
- **更新** — 在**更新**标签页中可批量下载更新，并按顺序安装已准备就绪的 APK。可在**设置**中通过**包含预览版更新**决定是否将预发布版本纳入更新候选项。
- **APK 校验** — 安装前会校验所下载 APK 的包名、签名证书、SHA-256 哈希值、版本号以及与当前设备 Android 版本的兼容性（`minSdk`），并拒绝可调试（debuggable）及仅限测试（test-only）的 APK。
- **旧版迁移** — 对于更改过包名的受支持应用，检测到旧版应用后会在应用详情页显示迁移说明。
- **外观与语言** — 采用 Material 3 界面，支持浅色/深色主题，并可在全部 10 种支持语言间自由切换。
- **开源许可** — 在**设置 → 开源许可**中可搜索组件列表，并查看各项的许可协议正文与版权声明。

## 选择安装程序

在**设置 → 安装程序**中，可选择 Android 默认安装程序、Shizuku、root、Sui 或第三方 APK 安装程序。使用第三方安装程序时，既可以指定某个应用，也可以每次安装时手动选择。

- Shizuku 与 Sui 仅在检测到可用时才会显示在选项中；若此前已选中的安装程序不再被检测到，会以“不可用”状态显示。
- 选择 root、Shizuku 或 Sui 时会立即检查权限，仅在获得授权后才会保存该设置。

## 支持语言

本应用支持以下 10 种语言：

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

你既可以通过应用内语言选择器（跟随系统语言 + 全部 10 种语言），也可以通过 Android 13 及以上系统的“应用语言”设置（`locales_config.xml`）切换显示语言。

## 发布构建

发布构建会使用 R8 优化代码（`minifyEnabled`）并移除未使用的资源（`shrinkResources`）。同时仅保留 `arm64-v8a` 目标 ABI 与上述 10 种语言资源，并剔除不必要的构建信息和库元数据，以控制 APK 体积。

[构建与签名说明](releasing.md) · [MIT License](../LICENSE)

## 支持开发

如果这个项目对你有帮助，欢迎通过 [GitHub Sponsors](https://github.com/sponsors/ryuya0124) 支持我的开发工作。

[![支持开发](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
