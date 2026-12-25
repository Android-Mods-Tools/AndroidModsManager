# ==============================================================================
# AndroidModsManager R8 Full Mode 最適化ルール
# ==============================================================================

# 積極的なインライン化・アクセス最適化・内部パッケージ集約を有効化
-optimizationpasses 5
-allowaccessmodification
-repackageclasses 'o'

# リフレクションで参照するメソッド名と引数型を保持する。
-keepclassmembers class rikka.shizuku.Shizuku {
    static *** newProcess(java.lang.String[], java.lang.String[], java.lang.String);
}

# プロバイダーとサービスの生成は AAPT、BinderContainer の名前と CREATOR は
# provider ライブラリの消費者向けルールで保持する。
