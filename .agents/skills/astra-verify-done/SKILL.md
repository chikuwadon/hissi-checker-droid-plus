---
name: astra-verify-done
description: Final check before saying a Codex task is done. Runs the proof command and relevant checks, compares the result to Done when, reviews the diff, and reports what was not covered. Use at the end of a task. Not for adding features.
---

# Verify before done

Codex best practices: have Codex create tests when needed, run the relevant checks, confirm the result, and review the work before you accept it.

## Procedure

1. Find the Done when for this task (from the brief, the prompt, or the project's AGENTS.md). If none exists, write one line yourself and show it.
2. Check in the real target, not a stand-in. Run the proof command through the project's normal entry points. Then run the checks that apply to the files you changed: tests, build, lint, type check, or a manual run. Use the project's own commands first.
3. If a check will not run, investigate and fix the cause. Do not skip it silently.
4. For a visual bug, record how you triggered it (screenshot, position, steps). OpenAI's Afterlight write-up: "Then ask it to save the view and repeat the same movement after the fix."
5. Compare the actual result to the Done when, item by item. Say met or not met for each.
6. Review the diff (`git diff`, or `/review` in Codex). Look for changes outside the task scope and remove or flag them.
7. Report in this order: the check commands and their output, then a short summary.
8. End with one line on what the checks did not cover (for example: not tested in a real browser, not tested on other operating systems).

## High-impact bugs

For a serious regression, get a second opinion before you ship the fix. OpenAI's Performance Factory team "added an adversarial review: a separate Codex session that tries to disprove the proposed diagnosis."

## Findings

When a review or a tool reports a problem, confirm it yourself before you act on it. Don't fix what you haven't reproduced.

## Don't

- Don't add new features or refactors while verifying.
- Don't claim done without showing the check output.
- Don't hide a failing or skipped check.
- Don't take actions beyond the task. OpenAI's launch page says Astra 6.3 may "continue past warnings or take actions beyond what the user had asked it to do".
- Don't mock, skip or weaken a test just to make it pass. If the test itself is wrong, say so and fix it openly.
