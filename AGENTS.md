# 開発ルール

## 既存の手順

- 開発環境、検証コマンド、PR、Actionsロック、秘密情報の取り扱いは `CONTRIBUTING.md` と `SECURITY.md` に従う。
- 署名鍵、APIキー、Cookie、個人情報、非公開ログをコミットしない。
- `.github/workflows/actions.lock` は手編集しない。ワークフローを変更した場合は、公式ツールでロックファイルを更新・検証する。
- リリースタグ、署名済みAPK、正式Releaseは変更しない。公開作業は別途明示許可がある場合のみ。
- 既存機能とAndroid 8.0+の互換性を維持し、必要な変更に対応するテストを追加する。

## Astra skills

必要なスキルだけを選び、該当する `.agents/skills/<name>/SKILL.md` を読む。上記のプロジェクトルールと実装・テストを優先する。
- タスク整理: `astra-task-brief`
- リファクタや依存更新: `astra-refactor`
- セキュリティ確認: `astra-security`
- 差分レビュー: `astra-code-review`
- 作業完了確認: `astra-verify-done`
- 必要なプロジェクト知識の記録: `astra-wiki`
