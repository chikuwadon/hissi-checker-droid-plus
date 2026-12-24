# 依存関係の照合 2026-12-24

## 対象と記録

- [resolved-20261224.json](resolved-20261224.json) は Gradle が実際に選択した185件のモジュール版と依存先を収録する。アプリ、テスト、ビルドスクリプト、解決された開発ツールの構成を含む。
- [freshness-20261224.json](freshness-20261224.json) は Google Maven と Maven Central の公開メタデータとの照合結果である。各項目に取得元、最新安定版、判定を記録する。
- [decisions-20261224.md](decisions-20261224.md) は更新を見送った候補と理由を示す。
- 解決結果はコミット `a3c713fa9b720d92b47a2f2209f193c0a001ab0e` と同一のビルド設定を使ったローカル実行で取得した。スナップショットのコミットSHAとrefはその版を示す。ジョブIDの `local` はローカル実行を示す。

## 更新結果

AndroidX Core 1.20.0、Activity 1.13.1、Fragment 1.9.2、AndroidX Annotation 1.11.0、JSpecify 1.0.1、JSON 20261213、Protobuf 4.37.1を採用した。ビルド時のASM 9.11.1、SLF4J 2.0.20、HTTP MIME 4.5.14、Commons Logging 1.4.0、Error Prone Annotations 2.54.0、Auto Value Annotations 1.11.1、Jimfs 1.3.2、JavaWriter 2.5.1も整合させた。

JDK 25、Gradle 9.9.4、AGP 9.5.3、Android SDK 37.0、Build Tools 37.0.0、GitHub Actionsの固定版は公開版と照合した。Kotlin 2.5.0はCodeQL CLI 2.27.7で実際にコンパイルが拒否されたため、2.4.21を維持する。CodeQL抽出は2.4.21で確認した。

## 再取得

```bash
gradle --no-daemon --no-configuration-cache \
  -I tools/resolved-dependency-snapshot.gradle \
  :app:testDebugUnitTest :app:lintDebug :app:assembleDebug exportResolvedDependencySnapshot
python3 tools/validate_resolved_dependency_snapshot.py \
  build/reports/dependencies/resolved-snapshot.json
python3 tools/audit_dependency_freshness.py \
  --snapshot build/reports/dependencies/resolved-snapshot.json \
  --output build/reports/dependencies/freshness.json
python3 -m unittest discover -s tools/tests -v
```

照合結果は版の候補を示す。ビルドツールが所有する依存や別々のコンパイラ構成に属する版は、親ツールの互換性に従って判断する。Mavenの索引が選択済みの版より古い場合は、その旨を個別に記録する。
