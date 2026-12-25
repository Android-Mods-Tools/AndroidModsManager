# リリース手順

## 署名鍵

非公開の`.signing/release.keystore`と`.signing/password`を用意します。aliasは`androidmods-release`です。鍵とパスワードはGit・CI・配布ファイル・ログに含めません。フォルダは700、ファイルは600で保持してください。

公開証明書 SHA-256：

```text
10f2f92725dbf2c4c4ae87f6149b6e3ac605c4278abae6128dff92b6a24359a6
```

## 作成

1. versionCodeを増やし、versionNameと `app/src/main/assets/legal/libraries.json` の `project` の版をそろえる。カタログへリリース別の版情報を登録しない。
2. テスト・lint・releaseビルド・依存ライセンス・カタログ検査を実行する。
3. READMEの対応環境・制限を確認し、開発用の検証記録を分けて記載する。
4. 変更をコミットし、作業ツリーをクリーンにする。
5. JDK 27とAndroid SDKの環境で実行する。

```sh
python3 tools/package_release.py --source-ref HEAD
```

スクリプトがrelease variantをビルドし、zipalign、apksigner署名検証、V1署名と関連エントリの不在確認、公開証明書の照合、APK構造検査を行います。`dist/`に署名済みAPK・同じコミットのソースZIP・署名検証結果・SHA256SUMSを作成します。

6. 署名済みrelease APKを実機で確認する。試験用Activityを追加しない。
7. mainへpushしてCIを確認し、同じコミットに新規タグを作成する。既存タグを移動しない。
8. 外部の利用者向けのRelease本文とともに4種類の配布物と自動生成したrelease-metadata.jsonを公開する。実験版はprereleaseにする。
9. Actions artifactを残さない。Release assetsは保持する。

Release本文には利用者が得られる動作、対応OS、導入・更新時の操作、既知の制限を記載します。内部クラス名、個人の設定値、hook件数、CIやテスト作業の報告は記載しません。
