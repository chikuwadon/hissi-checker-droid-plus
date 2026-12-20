# CodeQL: Kotlin対応のAdvanced setup

## 原因（2026-11-11）

旧CodeQL Default setupの `java-kotlin` 解析が `build-mode: none` で動作していたため、Kotlin 34ファイルが解析されず、Javaのテスト33ファイルだけを解析していた。依存関係の検出ではGradle 8.6が選択されたが、Android Gradle PluginにはGradle 9.6以上が必要だった。

旧設定のログ: https://github.com/chikuwadon/hissi-checker-droid-plus/actions/runs/42975771459

## 対応内容

`.github/workflows/codeql-advanced.yml` を追加して、次の構成で解析する。

- Java/Kotlin: JDK 17、Gradle 9.9.1、Android SDK Platform 37、CodeQL `build-mode: manual`
- `gradle --no-daemon --no-build-cache --rerun-tasks :app:assembleDebug :app:testDebugUnitTest` の実行によってKotlinの抽出を行う
- Python / GitHub Actions: 別ジョブでCodeQLを実行
- push（main）、pull_request（main）、毎週月曜日03:23 UTC、workflow_dispatchで実行
- 解析結果をCode Scanningへアップロードする（`security-events: write`）
- `.github/workflows/actions.lock` を使いCodeQL Actionの依存を固定し、`gh actions-lock --verify` で整合性を検証

2026-11-11の検証用ワークフローでは、Kotlin **34/34**、Java **33/33**、PythonおよびGitHub Actionsの解析が成功した。

事前のドライラン: https://github.com/chikuwadon/hissi-checker-droid-plus/actions/runs/42976849810

## 開発環境の更新（2026-11-26）

Gradle のセキュリティ修正版 9.9.2 を採用した。上記の2026-11-11当時の構成記録は歴史的記録として維持する。現行の CodeQL ビルド、Android CI、監査済み依存グラフの生成はすべて Gradle 9.9.2 を使用する。

## 運用・確認

従来のDefault setupは新しいAdvanced setupと同時稼働させない。ユーザーがGitHub管理画面で設定を切り替えた後に、本ワークフローの解析結果アップロードを有効化する。

mainにマージした後は、[CodeQL status](https://github.com/chikuwadon/hissi-checker-droid-plus/security/code-scanning/tools/CodeQL/status/) で現在の分析がKotlinを含むこと、各ジョブの終了と結果アップロードが成功したことを確認する。旧設定で生成された歴史的な警告は個々の過去の実行ログに残る場合がある。

CIやAndroidアプリ本体の変更は伴わない。公開済みのリリースタグや署名済みAPKは維持する。

## 2026-12-12 toolchain verification

Gradle 9.9.4, Gradle Actions 6.5.0 and CodeQL Action 4.39.6 passed CI. Kotlin 2.5.0 passed Android CI and dependency auditing but CodeQL 2.27.6 rejected it (requires Kotlin below 2.4.30). Retain Kotlin 2.4.21 until extractor support advances. All five workflows passed at 6f658c4964bd8cca3fcc285f3e2b175d1bb3431c. No release authorized.

## 2026-12-12: JDK, SDK and JUnit validation

JDK 25, Gradle 9.9.4, Build Tools 37.0.0 and target API 37 passed CI. JUnit 6.1.3 runs existing JUnit 4 tests via Vintage; native Jupiter migration remains pending. Official repo1.maven.org is restricted to org.junit groups to address repeated Central HTTP 429 failures. Dependency audit retains original resolution exceptions. All five workflows passed at 73a28ca6; signed QA artifact 16603168018. API 37 device regression testing remains required. Kotlin 2.5.0 remains blocked by CodeQL compatibility. No production release authorized.

### Jupiter source migration

At 6968561e all 79 test files were migrated to Jupiter and direct JUnit 4/Vintage dependencies removed. Full CI and resolved dependency verification are pending; do not treat source migration as release approval.


## 2026-12-12 maintenance verification

AGP 9.5.3 / Gradle 9.9.4 / JDK 25 / Build Tools 37.0.0 / Jupiter 6.1.3: all five workflows passed at d4e4cd58. The resolved dependency validator rejects JUnit 4 and Vintage and requires Jupiter and launcher 6.1.3. Kotlin 2.4.21 remains pinned because CodeQL 2.27.6 rejects Kotlin 2.5.0. API 37 device regression remains required before release.

## 2026-12-13 dependency maintenance verification

At `06f426af`, all five CI workflows passed, including Android CI (49088787342), CodeQL (49088787325) and audited dependency submission (49088787346). JUnit Jupiter 6.1.3 replaces JUnit 4/Vintage. AndroidX constraints and serialization 1.13.0 alignment are guarded by the actual-resolution validator. Coroutines 1.8.0 is permitted only for Kotlin compiler embeddable/runner 2.4.21; application and buildscript coroutine alignment uses 1.11.0. Kotlin 2.5.0 remains blocked by the previously observed CodeQL compiler compatibility error. Signed QA artifact: 16666235265. Android 8 and API 37 device regression testing remains outstanding; this is not release approval.

## 2026-12-20 dev.6 integration

Reconcile maintenance PR #44 against dev.6 without replacing its application sources, versionCode 141, minSdk 26 or signing rules. Retain the 397-test / 84-suite minimum and migrate all current test files to Jupiter, including the dev.6 regression tests and JSON test dependency. Apply CodeQL Action 4.39.7 and Gradle Actions 6.5.0. CodeQL CLI 2.27.7 release notes describe the credential security fixes, and the upstream language-pack comparison between codeql-cli/v2.27.6 and codeql-cli/v2.27.7 reports identical trees. There is no confirmed advance in Kotlin extractor support; retain Kotlin 2.4.21 rather than bypass CodeQL or repeat the known incompatible upgrade. Revisit #43 when upstream supports Kotlin 2.5.0. Full CI and signed APK verification on the integrated revision remain the acceptance gate; no release is authorized.
