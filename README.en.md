# Android Mods Manager

[日本語](README.md) · English · [한국어](docs/README.ko.md) · [简体中文](docs/README.zh-CN.md) · [繁體中文](docs/README.zh-TW.md) · [Русский](docs/README.ru.md) · [Português (Brasil)](docs/README.pt-BR.md) · [Bahasa Indonesia](docs/README.id.md) · [Türkçe](docs/README.tr.md) · [Español](docs/README.es.md)

Android Mods Manager lets you search for, install, and update apps from Android Mods Tools on a single screen.

- **Requirements** — Android 15 (API 35) or later on ARM64 (`arm64-v8a`) only. You don’t need root or Vector for normal use.
- **Download** — Get the APK from [GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases).

## Public catalog

You can refresh the [public catalog](catalog/apps.json) while the app is running. The APK includes a copy generated from the same file at build time, so you can browse the app list offline.

The catalog currently lists nine apps.

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## Key features

- **Search** — Search by app name, description, or package name and filter by installation status.
- **Release checks** — The manager checks public GitHub releases in parallel, up to 4 at a time without authentication or 6 with an optional GitHub personal access token. It uses ETags to check for changes, reuses cached data on HTTP 304 responses, and adjusts retry timing to respect rate limits.
- **Updates** — In the **Updates** tab, download updates in bulk and install the prepared APKs in sequence. Use **Include preview releases** in Settings to choose whether prereleases appear as update candidates.
- **APK verification** — Before installation, the manager checks each downloaded APK’s package name, signing certificate, SHA-256 hash, version, and compatibility with the device’s Android version (`minSdk`). It rejects debuggable and test-only APKs.
- **Migration** — For supported apps that have changed package names, the app details screen shows migration instructions when the manager detects the previous package.
- **Appearance and language** — The Material 3 interface supports light and dark themes and lets you switch among all 10 supported languages.
- **Licenses** — Under **Settings → Licenses**, search the component list and open an entry to read its license text and copyright notices.

## Choosing an installer

Under **Settings → Installer**, choose Android’s default installer, Shizuku, root, Sui, or a third-party APK installer. For third-party installers, you can specify an app or choose one each time.

- Shizuku and Sui appear only when detected. If the selected installer is no longer detected, it remains listed as “unavailable.”
- When you select root, Shizuku, or Sui, the manager checks permissions immediately and saves the selection only if access is granted.

## Supported languages

The app supports 10 languages:

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

You can change the display language from either the in-app language picker (system default plus all 10 languages) or Android 13+ per-app language settings (`locales_config.xml`).

## Release builds

Release builds use R8 to optimize code (`minifyEnabled`) and remove unused resources (`shrinkResources`). To keep the APK small, builds target only the `arm64-v8a` ABI, retain only the 10 supported language resources, and exclude unnecessary build and library metadata.

[Build and signing instructions](docs/releasing.md) · [MIT License](LICENSE)

## Support development

If this project helps you, consider supporting my work on [GitHub Sponsors](https://github.com/sponsors/ryuya0124).

[![Support development](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
