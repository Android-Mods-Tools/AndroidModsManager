# Android Mods Manager

日本語 · [English](README.en.md) · [한국어](docs/README.ko.md) · [简体中文](docs/README.zh-CN.md) · [繁體中文](docs/README.zh-TW.md) · [Русский](docs/README.ru.md) · [Português (Brasil)](docs/README.pt-BR.md) · [Bahasa Indonesia](docs/README.id.md) · [Türkçe](docs/README.tr.md) · [Español](docs/README.es.md)

Android Mods Tools のアプリをひとつの画面で検索・インストール・更新できる Android 向け管理アプリです。

- **動作環境**　Android 15（API 35）以降、ARM64（`arm64-v8a`）専用です。通常の利用に root や Vector は不要です。
- **ダウンロード**　[GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases) から APK を入手できます。

## 公開カタログ

アプリの起動中に[公開カタログ](catalog/apps.json)を更新できます。ビルド時に同じファイルから生成したカタログを APK に同梱しているため、オフラインでもアプリ一覧を閲覧できます。

現在の掲載アプリは次の9件です。

- Android Mods Manager
- Dark App Tools
- Package Installer Compatibility
- Tail ADB
- Legacy Game Tools
- Rain Compatibility Tools
- Profile Tools
- Speaker Sound Tools
- App Isolation Tools

## 主な機能

- **検索**　アプリ名、説明、パッケージ名で検索し、インストール済み・未インストールで絞り込めます。
- **リリース確認**　GitHub の公開リリースを未認証時は最大4件、GitHub 個人アクセストークン（任意）での認証時は最大6件まで並列に確認します。ETag で変更の有無を確認し、HTTP 304 の場合はキャッシュを再利用します。レート制限に応じて再試行のタイミングを調整します。
- **更新**　「更新」タブで更新をまとめてダウンロードし、準備済みの APK を順にインストールできます。設定の「実験版の更新を含める」で、プレリリースを更新候補に含めるかどうかを選べます。
- **APK の検証**　インストール前に、ダウンロードした APK のパッケージ名、署名証明書、SHA-256、バージョン、端末の Android バージョンとの互換性（`minSdk`）を確認します。デバッグ可能な APK とテスト専用の APK は拒否します。
- **旧版からの移行**　パッケージ名が変更された移行対象アプリでは、旧版を検出するとアプリの詳細画面に移行手順を表示します。
- **表示と言語**　Material 3 のライト／ダークテーマに対応し、表示言語を全 10 言語から切り替えられます。
- **ライセンス**　「設定 → ライセンス」でコンポーネント一覧を検索し、各項目のライセンス本文や著作権表示を確認できます。

## インストーラーの選択

「設定 → インストーラー」で、Android 標準のインストーラー（デフォルト）、Shizuku、root、Sui、サードパーティ製の APK インストーラーを選べます。サードパーティ製の場合は、特定のアプリを指定するか、毎回選択できます。

- Shizuku と Sui は、検出された場合のみ候補に表示されます。選択済みのものが検出されなくなった場合は「未検出」と表示されます。
- root、Shizuku、Sui を選ぶと、その場で権限を確認し、許可されている場合にのみ設定を保存します。

## 対応言語

次の 10 言語に対応しています。

- English / 日本語 / 한국어 / 简体中文 / 繁體中文 / Русский / Português (Brasil) / Bahasa Indonesia / Türkçe / Español

アプリ内の言語ピッカー（システム既定＋全 10 言語）と、Android 13 以降の OS「アプリの言語」設定（`locales_config.xml`）の両方から表示言語を切り替えられます。

## リリースビルド

R8 でコードを最適化し（`minifyEnabled`）、未使用のリソースを削除します（`shrinkResources`）。さらに、対象 ABI を `arm64-v8a`、言語リソースを対応する 10 言語に限定し、不要なビルド情報やライブラリのメタデータを除外して APK のサイズを抑えています。

[開発・署名手順](docs/releasing.md) · [MIT License](LICENSE)

## 開発を応援する

このプロジェクトが役に立ったら、[GitHub Sponsors](https://github.com/sponsors/ryuya0124) で開発を応援していただけるとうれしいです。

[![開発を応援する](https://img.shields.io/badge/Sponsor-EA4AAA?style=for-the-badge&logo=githubsponsors&logoColor=white)](https://github.com/sponsors/ryuya0124)
