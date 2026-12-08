# Android Mods Manager

日本語 · [English](README.en.md)

Android Mods Toolsのアプリをひとつの画面で探し、インストール・更新できるAndroidアプリです。Android 15以降に対応します。rootやVectorは不要です。

- 公開カタログ（[`catalog/apps.json`](catalog/apps.json)）は起動中に更新でき、同梱カタログはオフラインでも表示できます。
- 複数アプリの公開リリースを並列に確認（未認証時は最大4件、任意のGitHub個人アクセストークン設定時は最大6件）し、ETagによる差分確認とレート制限に応じた再試行制御を行います。
- ダウンロードしたAPKのパッケージ名・署名証明書・SHA-256・バージョンを照合し、OS非対応APKも検出します。
- インストール方法は「設定 → インストーラー」から、デフォルトのAndroidインストーラー、Shizuku、root、Sui、サードパーティ製インストーラー（特定アプリの指定または毎回選択）を選べます。未検出のShizuku／Suiは選択肢に表示せず、root・Shizuku・Sui選択時はその場で権限を確認してから設定を保存します。
- 実験版を含める切替、更新の一括準備・順次インストール、パッケージ名変更に伴う旧版からの移行案内、日本語／英語UI、ライト／ダークモード、アプリ内ライセンス一覧に対応します。

[GitHub Releases](https://github.com/Android-Mods-Tools/AndroidModsManager/releases) · [開発・署名手順](docs/releasing.md)

OneUI Mods Managerと同じコードベースを使用しています。MIT License。
