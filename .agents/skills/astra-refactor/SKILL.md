---
name: astra-refactor
description: Refactor or migrate code with GPT-6.3 Astra without breaking it. State the current behavior, the improvement and the smallest check, change one theme per pass, record every migration decision, delete the old path and run the check after each pass. Use for cleanups, renames, upgrades and moves.
---

# Refactor and migrate with Astra 6.3

Codex's refactoring use case: state the current behavior, the improvement you want and the "smallest check" that shows nothing broke, then change one theme per pass.
Codex's migration use case: one ExecPlan per part, and "record every decision".

Codex shows the model only skill names, so call this skill by name: `$astra-refactor ...`.

## 1. Before you touch code

1. Write the current behavior in 2 to 5 lines: inputs, outputs, side effects, and the public names other code uses.
2. Write the improvement in one sentence: what gets simpler, faster or safer.
3. Name the smallest check: one command that shows the behavior did not change. If there is none, write it first and run it on the old code, so you know it passes before you start.
4. List what must not change: public APIs, file formats, CLI flags, database schema.
5. Pick one theme for this pass: rename, extract, move, delete dead code, or upgrade one dependency.

## 2. One pass

1. Change only this pass's theme. Note other problems for a later pass.
2. Delete the old code path by default. Ask before you add an alias, shim or fallback (this repo's AGENTS.md rule).
3. Run the smallest check, then the project's own checks.
4. Review the diff: only this theme's changes, no reformatting of untouched code.
5. Commit the pass on its own. Codex's orchestrator prompt: "Do not amend a commit unless explicitly requested to do so."

## 3. Tests sized to the change

OpenAI's testing prompt in the Astra prompting guide:
- "Do not write tests for reversible, low-impact changes that mirror the implementation. If you do choose to verify your work with tests, make sure that the tests are meaningful and necessary to verify implementation."
- "Run tests appropriate to the change and complete required checks. Once those pass, broaden or repeat testing only when new changes, failures, or unresolved concerns justify it; otherwise, continue toward completing the task."

What that means here:
- A pure rename or move: the build and the existing tests are enough.
- Changed logic: a test that pins the old behavior, written and passing before the change.
- Never edit a test to match new behavior unless that change was asked for.

## 4. Migrations

A migration (framework, language version, library, database) is many passes.
1. Split it into parts that can ship one by one.
2. For each part, write a short ExecPlan in the repo (template below).
3. Keep the decision log in the plan. Codex's migration use case: "record every decision". Add the reason for each one.
4. Migrate one part, run its check, commit, update the plan. Then the next part.
5. Remove the old version as soon as nothing uses it.

Our template:

```md
# ExecPlan: <part>
Goal: <what moves to what>
Files: <paths>
Steps:
1. <step>
Check: <command that proves this part works>
Rollback: <how to undo this part>
Decisions:
- <date>: <decision>, because <reason>
```

## 5. Bugs you find on the way

A refactor is not a bug fix. If you find a bug, note it and fix it in its own pass:
1. Write the repro steps. Codex docs: repro steps "matter more than a high-level description".
2. Fix it, "re-run the repro", and "add a regression test if feasible".

## 6. Big refactors in parallel

- One theme per agent, one writer per file. Plan the split with $astra-subagents.
- Parts that edit the same files run in separate worktrees. Codex best practices list this mistake: "Running live tasks on the same files without using Git worktrees".
- A long migration that can check its own progress: $astra-persistent-mode.
- Finish with $astra-verify-done.

## Don't

- Don't mix a refactor with new features or behavior changes in one pass.
- Don't keep the old path "just in case". Ask first.
- Don't weaken or delete tests to make a refactor pass.
- Don't reformat files you did not need to change.
- Don't run `git reset --hard` or `git checkout --` unless the user approved it. Codex's orchestrator prompt says the same.
- Don't start a migration without a check that already passes on the old code.

## Sources

- Codex use cases, Refactor your codebase and Code migrations: learn.chatgpt.com/use-cases/refactor-your-codebase and learn.chatgpt.com/use-cases/code-migrations
- Prompting Codex (repro steps): learn.chatgpt.com/docs/prompting
- OpenAI GPT-6 Astra prompting guide, bundled in openai/codex at codex-rs/skills/src/assets/samples/openai-docs/references/prompting-guide.md
- Codex orchestrator prompt in openai/codex: codex-rs/core/templates/agents/orchestrator.md
- Codex best practices: learn.chatgpt.com/guides/best-practices
- Delete the old path and ask before a shim: Peter Steinberger's agent-scripts AGENTS.MD (see SOURCES.md)
