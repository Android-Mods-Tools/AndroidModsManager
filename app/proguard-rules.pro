# ==============================================================================
# AndroidModsManager R8 Full Mode 最適化ルール
# ==============================================================================

# 積極的なインライン化・アクセス最適化・内部パッケージ集約を有効化
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'o'

# Shizuku / Sui のリフレクション呼び出し（Shizuku.newProcess）および Binder / AIDL / Provider 境界を保持
-keep class rikka.shizuku.** { *; }
-keep class rikka.sui.** { *; }
-keep interface moe.shizuku.** { *; }
-keep class moe.shizuku.** { *; }

# AndroidManifest 登録コンポーネント
-keep class dev.ryuya.androidmods.DownloadService { *; }
