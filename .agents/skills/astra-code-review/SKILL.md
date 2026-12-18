---
name: astra-code-review
description: Make Codex review pull requests with your project's own rules. Write two or three Code Review Rules in AGENTS.md, each with the invariant and a safe path, test them on three changes, then run /review. Use when reviewers keep repeating the same comment. Skip formatting checks.
---

# Review code with your own rules

OpenAI's blog on custom Code Review rules: "In the primary suite, rule-guided variants recovered 98% of the required custom findings, compared with 58.3% in the baseline control."
Same post: "Small, scoped sets with an explicit safe path helped Codex focus on what was most useful without applying a rule to every nearby change."

Codex shows the model only skill names, so call this skill by name: `$astra-code-review ...`.

## 1. Pick the rules

- "Start with a consequential, non-obvious invariant. Encode a check reviewers repeatedly explain, such as a compatibility requirement or data boundary. If removing a rule would not change the review, leave it out."
- "Keep formatting and other mechanical checks in CI. Save repository rules for the questions a reviewer would otherwise have to ask again."
- Start small: "add two or three rules to the applicable `AGENTS.md` file and open a representative pull request."

## 2. Write each rule with its safe path

OpenAI's example, under a `## Code Review Rules` section of AGENTS.md:

```md
## Code Review Rules
### Breaking changes
Search for breaking changes in external integration surfaces:
- raw response item events (`rawResponseItem/*`), even while experimental
```

Then give the author a way out. The blog: "State the invariant and the safe path. The `rawResponseItem/*` rule identifies the compatibility risk. “Keep the existing name or add a backward-compatible event” gives authors a clear alternative."

Our fill-in template in the same shape (ours, not OpenAI's):

```md
## Code Review Rules
### <short name of the risk>
<What must stay true, in one sentence.>
- Flag: <the change that breaks it, described as an outcome>
- Safe path: <what the author should do instead>
```

Our example:

```md
### Public API responses
Fields in public API responses never disappear or change type.
- Flag: a removed, renamed or retyped field in a public response
- Safe path: keep the old field and add the new one next to it, or ship a new API version
```

Where rules go. The blog: "Scope rules to the code they govern. Put repository-wide guidance at the root and service-specific guidance in a nested `AGENTS.md`."
Keep them alive: "Keep rules durable and current. Describe outcomes, not function names that may change. Review updates to the rules and narrow or remove guidance that repeatedly produces noise."

## 3. Test the rules before you trust them

The blog: "Try one change that should trigger the rule, one safe counterexample, and one unrelated change."
- The change that should trigger: the review flags it.
- The safe counterexample: no finding. If it is flagged, narrow the rule or make the safe path clearer.
- The unrelated change: the rule does not come up.

A prompt for it (ours):

```text
Make three throwaway branches for the "Public API responses" rule in AGENTS.md: one change that breaks it, one that follows its safe path, and one unrelated change. Review each branch and tell me which ones the rule flagged. Delete the branches after.
```

## 4. Run the review

Codex docs: "Type `/review` to open the CLI review presets. Codex starts a dedicated reviewer that reads the selected diff and reports prioritized, actionable findings without changing your working tree."
And: "The review appears as a turn in the transcript. Set `review_model` in `config.toml` when you want reviews to use a different model from the current session."

Optional, in `~/.codex/config.toml` (our example: everyday work on another model, reviews on Astra):

```toml
review_model = "gpt-6.3-astra"
```

Without the chat: `codex review --uncommitted` reviews your local changes, and `codex review --base origin/main` reviews a branch. A bare `codex review` with no scope fails on Codex 0.178.0.

A useful report puts findings first, the most severe first, each with file and line. If there are no findings, it says so and names what it could not check.

The blog is clear about its limits: "Codex Code Review is still an additional reviewer; tests, branch protections, and required approvals continue to provide hard enforcement."

## 5. Turn repeated PR comments into rules

From OpenAI's "Maintaining software with the GPT-6 family": "I commented on its pull requests, then asked Astra to look at my comments, incorporate my feedback, and develop a new prompt to scan our entire codebase."

A prompt for it (ours; it needs the GitHub CLI, gh, signed in):

```text
Read the review comments on my last 20 merged pull requests. Find the points I made more than once. For each, draft a Code Review Rule for AGENTS.md with the invariant and a safe path. Show me the drafts and don't edit AGENTS.md yet.
```

Then test each new rule as in step 3.

## 6. Scanning a whole codebase

Same post: "In this comparison, GPT-6.1 Sol Ultra produced 92% as many findings as GPT-6 Astra Ultra at 14% of the API cost."
That test used older models (GPT-6.1 Sol Ultra against GPT-6 Astra Ultra), not GPT-6.3 Astra. Our advice: for a wide scan, run the cheaper model on a sample first, compare its findings with Astra's, then pick the model for the full run.

## Don't

- Don't write rules for formatting or lint. CI does that.
- Don't add a rule that would not change the review.
- Don't name functions that may change. Describe the outcome.
- Don't write a rule without a safe path.
- Don't skip the three-change test.
- Don't keep a rule that keeps producing noise. Narrow it or remove it.
- Don't treat the review as the gate. Tests, branch protections and required approvals still enforce.

## Sources

- OpenAI blog, Custom Code Review rules for Codex (Hari Srikanth, 2026-07-20): developers.openai.com/blog/custom-code-review-rules-for-codex
- Codex docs, Code review: learn.chatgpt.com/docs/code-review
- OpenAI blog, Maintaining software with the GPT-6 family (Rodrigo Roim, 2026-10-14): developers.openai.com/blog/maintaining-software-with-the-gpt-6-family
- Codex source, review_model and `codex review`: github.com/openai/codex (codex-rs/config/src/config_toml.rs, codex-rs/cli/src/main.rs)
