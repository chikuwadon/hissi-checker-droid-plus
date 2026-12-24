# CI/CD性能監査

## 基準と計測方法

2026-12-25 JSTに、v1.4.0の公開コミットを検証したGitHub Actionsのログを確認しました。次の値は各ジョブの最初と最後のログ時刻の差です。並列実行のため合計はパイプラインの経過時間を表しません。

| ワークフロー | 実行 | ジョブ時間 |
| --- | --- | --- |
| Android CI / verify | [51619202524](https://github.com/chikuwadon/hissi-checker-droid-plus/actions/runs/51619202524) | 280秒 |
| CodeQL / Java・Kotlin | [51619202462](https://github.com/chikuwadon/hissi-checker-droid-plus/actions/runs/51619202462) | 225秒 |
| Gradle依存関係監査 / generate | [51619202411](https://github.com/chikuwadon/hissi-checker-droid-plus/actions/runs/51619202411) | 207秒 |
| Actionsロック検証 | [51619202500](https://github.com/chikuwadon/hissi-checker-droid-plus/actions/runs/51619202500) | 7秒 |

PR #51のAndroid CIは298秒、依存関係監査は223秒でした。署名処理の有無、キャッシュ、ランナーの状態で結果は変動します。比較時は同じイベント、同じジョブ、同等の署名条件を使用します。

## ボトルネックと対応

- Android CIではSDK準備、Gradle設定、テスト・Lint・APK生成、署名APK生成が主な処理でした。SDKが完全なら追加インストールを省き、buildEnvironmentとデバッグ検証を同じGradle起動にまとめます。署名ビルドと署名照合は従来どおり実施します。
- CodeQLはソース抽出のための再コンパイルが必要です。アプリと単体テストのKotlinをコンパイルし、テスト実行はAndroid CIに集約します。CodeQLではビルドキャッシュを使わず、再コンパイルを維持します。
- 依存関係監査ではテストを再実行していたため、アプリ・テストのコンパイルとLintを維持して実行のみを省きます。実際の選択グラフ、公式メタデータとの照合、検証、成果物保存、main限定の提出は継続します。
- 古いPRの実行を同じPRの新しい実行でキャンセルします。mainへのpush、手動実行、定期実行は独立したグループで実行し、公開処理をキャンセルしません。
- 署名済みAPKのアップロードは再圧縮を無効にします。署名、バージョン、証明書、SHA-256の検証は維持します。
- Kotlinのビルドキャッシュは既存のセキュリティ制約に従って無効のままです。依存関係キャッシュとは別の設定です。

## 検証

```bash
python3 -m unittest discover -s tools/tests -v
bash -n tools/ci-android-sdk.sh
git diff --check
```

PRではAndroid CI、CodeQL、依存関係監査、Actionsロック検証の結果を確認します。SDKの再利用、欠損検出、インストール失敗の伝播はSDK準備スクリプトのテストで確認します。ジョブ時間はActionsのログ時刻で再計測します。
