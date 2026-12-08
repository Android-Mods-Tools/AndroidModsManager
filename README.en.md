# Android Mods Manager

[日本語](README.md) · English

Browse, install, and update applications from Android Mods Tools. Requires Android 15 or later; root and Vector are not required.

- Refresh the public catalog ([`catalog/apps.json`](catalog/apps.json)) while the app is running, or browse the bundled catalog offline.
- Check public GitHub releases in parallel (up to 4 unauthenticated, or up to 6 with an optional GitHub personal access token), with ETag / 304 conditional requests and rate-limit-aware retry handling.
- Verify each downloaded APK's package name, signing certificate, SHA-256 hash, version, and Android version compatibility before installation.
- Choose your preferred installer under **Settings → Installer**: Android's default installer, Shizuku, root, Sui, or third-party APK installers (a specific app or choose each time). Unavailable Shizuku/Sui brokers are hidden, and root, Shizuku, or Sui permissions are verified immediately when selected.
- Includes a preview release toggle, batch update preparation and sequential install, migration guidance when a module changes its package name, Japanese and English UI, light and dark themes, and an in-app license list.

[GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases) · [Build and signing instructions](docs/releasing.md)

Based on OneUI Mods Manager. MIT License.
