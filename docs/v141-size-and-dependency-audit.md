# v1.4.1 コード・容量・依存関係監査

## 現状（2026-12-27 静的確認）

正式 v1.4.0 APK は公開メタデータ上 1,727,530 bytes。実ファイルの内訳は未測定。
主要なソース資産は launcher foreground PNG 62,931 bytes、launcher PNG 18,930 bytes、offline boards 31,333 bytes、third-party licenses 13,042 bytes。ソースサイズは APK 内の圧縮サイズではない。

R8 minifyEnabled / shrinkResources は有効。HomeActivity の永続設定名と Fragment / ViewModel の復元用 keep 規則は維持する。ライセンス、オフライン板一覧、Material UI、Android 8 対応を容量削減のために削除しない。

## 測定と採用条件

1. 同一署名・同一 release 設定で APK の ZIP エントリ別圧縮サイズ、DEX、resources.arsc、画像、assets を比較する。
2. R8 mapping / usage / seeds が生成される場合は確認し、反射・復元・外部起動を含む回帰検証なしに keep 規則を緩めない。
3. PNG は可逆圧縮のみ候補とし、画素・アルファ・表示密度を維持し、最終 APK で効果を確認する。
4. 直接依存、実行時間接依存、テスト、ビルド専用構成を分離して評価する。BOM や constraints はそれ自体が実行時コードを追加するとは限らない。
5. docs/dependencies/README.md の既存手順で解決グラフと公式メタデータを再取得する。12月24日の185モジュール・48保留候補は過去の記録であり、現在の最新版を保証しない。
6. Kotlin 2.5.0 は既存の CodeQL 非互換記録があるため、抽出器の対応と実際の CI 成功を確認するまで更新しない。ビルドキャッシュも既存のセキュリティ対策を解除する前に独立したコンパイラ構成を含めて検証する。

## 未完了

最新依存解決、脆弱性再照合、APK バイナリ比較、実機性能測定、コードの責務分離、必須 CI と署名 QA APK。正式リリースは対象外。

## 2026-12-27 公式メタデータ再照合

GitHub Actions run 51977681732 / artifact 17923611567: 成功。12月24日の解決済み185座標を再照合し、current 137、update-available 44、prerelease-selected 2、selected-ahead-of-index 2、metadata-unavailable 0。既存48保留候補の範囲内。新規の依存解決ではない。

取得ZIP SHA-256: dc2e371c6ccf89f02b1ced1bf4f4b51a246630706e6320c187cdc2a598cf92b9
freshness.json SHA-256: cc8376eb101c7dea5430405fd61ba4478bc11ba5928f172d9726e154bb354f55
両方とも取得ファイルの実測値と配布記録が一致。互換性未検証の強制更新は行わない。

## Lossless PNG audit

Run 51978976957 succeeded against dev a2143b8fd20fbc96ec9cf0dd1ac57cb1be4bcbb6. Pillow 12.1.1 preserved RGBA pixels, dimensions and checked color metadata. Foreground PNG: 62931 -> 62931 bytes; launcher PNG: 18930 -> 18930 bytes. No replacement adopted. This establishes no benefit from this encoder, not global PNG optimality. Signed APK comparison remains pending.

Dependency audit run 51977681732 reported 185 modules (137 current, 2 prerelease-selected, 44 update-available, 2 selected-ahead-of-index). Individual candidate equivalence and extracted JSON checksum require independent artifact verification; aggregate logs alone do not establish either.
