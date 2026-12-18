---
name: astra-evals
description: Check that an AGENTS.md rule or a skill really helps before you keep it. Replay a past Codex session with and without one rule, and test a skill with prompts that should and should not trigger it, scored from codex exec --json events. Use after adding or changing a rule or skill.
---

# Check that a rule or skill really helps

Every rule in AGENTS.md and every skill costs attention on every task. Keep the ones that change what Codex does for the better, and remove the rest.
Two OpenAI blog posts show how to measure that: Rodrigo Roim replays past sessions with and without one rule, and Dominik Kundel and Gabriel Chua test skills with small eval sets.

Codex shows the model only skill names, so call this skill by name: `$astra-evals ...`.

## 1. Test one AGENTS.md rule with a replay

Roim's prompt, ready to paste (the blog ran it with GPT-6.1 Sol at Medium):

```text
Look through my recent Codex sessions and find one AGENTS.md instruction that appears to have misdirected an agent or caused unnecessary work. Choose the original session prompt where that happened. Replay that same prompt twice from the same repository snapshot and model:
1. With the current AGENTS.md instruction unchanged.
2. With only that one instruction removed or fixed.
Compare task quality, agent behavior, tool calls, token usage, runtime, and cost. Show the instruction and whether updating it helped.
```

- One rule per replay. The snapshot, the model and the prompt stay the same; only the rule changes.
- To test a rule you want to add, use the same two runs the other way round: without the rule, then with it. This variant is ours.
- A replay runs the task twice, so it costs two runs. Test the rules you doubt, not every line.

## 2. Test a skill with prompts that should and should not trigger it

Kundel and Chua's example eval set:

```text
id,should_trigger,prompt
test-01,true,"Create a demo app named `devday-demo` using the $setup-demo-app skill"
test-02,true,"Set up a minimal React demo app with Tailwind for quick UI experiments"
test-03,true,"Create a small demo app to showcase the Responses API"
test-04,false,"Add Tailwind styling to my existing React app"
```

Why the last row matters, in their words: "Including at least one `should_trigger=false` case helps catch false positives, where Codex selects the skill too eagerly and scaffolds a new project when the user wanted an incremental change to an existing one."

Steps:
1. Write 4 to 10 prompts for your skill in the same CSV shape: some that name the skill, some that only describe the task, and at least one that should not trigger it. The 4 to 10 range is ours.
2. Run each prompt on its own copy of the repo, so runs don't mix: `codex exec --worktree --sandbox workspace-write --json "PROMPT" > evals/test-01.jsonl` (codex exec is read-only by default, and a skill that builds something needs to write), or a temporary clone.
3. Score what happened, not how the answer reads. Their words: "use `codex exec --json` so your eval harness can score what actually happened, not just whether the final output looks right. When you enable `--json`, `stdout` becomes a JSONL stream of structured events."
4. Open one JSONL file first and see which event types your Codex version writes. Then score each row from those events: which commands ran, which files changed, and whether the skill's work happened. For should_trigger=true the skill's work must be there; for false it must not.
5. Fix the skill (often its name or description), then rerun the same CSV. Keep the CSV next to the skill so you can rerun it after every change.

## 3. Keep skill names clear and descriptions short

Codex CLI 0.178 leaves descriptions out of the skill list by default (the omit_skill_descriptions feature), so the model picks a skill by its name first. Descriptions still show in the skill picker and when that feature is off, and there Eric Provencher's warning applies: "But many descriptions are far too long, and when you add too many skills, Codex starts shortening their descriptions to fit. The model ends up seeing less of each description, making it harder to know which skill to pick."
- Say what the skill does and when to use it, in one or two sentences.
- This repo's validator caps a description at 300 characters. That number is ours, not OpenAI's.
- Codex 0.176.0 and later show only skill names and locations by default (see $astra-task-brief), so the name itself has to say what the skill does.

## 4. Keep, fix or remove

- The replay shows the rule helps (better result, fewer tool calls, lower cost): keep it.
- No difference: remove it with $astra-tune-instructions. Same result with less text.
- It hurts: remove or fix it. If the old mistake comes back, add one line with $astra-retro.
- A skill that fails its should_trigger=false row: narrow its name and description, then rerun.

## Optional: let local tests run without asking

Provencher: "You can use `AGENTS.md` to give it permission for a specific workflow you know is safe, such as a local test suite:"

```text
The local tests use disposable fixtures and have no production access. Run them, fix failures caused by the requested change, and rerun affected tests without asking for approval at each step.
```

Add this line only if every word of it is true for your project.

## Don't

- Don't judge a rule or skill by one run or by how the final answer reads.
- Don't change two rules in one replay.
- Don't replay on a different snapshot or model than the original run.
- Don't skip the should_trigger=false case.
- Don't run evals in your working checkout. Use a worktree or a temporary clone.
- Don't invent JSONL event names. Read a real file first.
- Don't keep a rule because it sounds right. Keep it because the replay shows it helps.

## Sources

- Rodrigo Roim, "Maintaining software with the GPT-6 family", OpenAI developer blog, 2026-10-14: developers.openai.com/blog/maintaining-software-with-the-gpt-6-family
- Dominik Kundel and Gabriel Chua, "Testing Agent Skills Systematically with Evals", OpenAI developer blog, 2026-01-22: developers.openai.com/blog/eval-skills
- Eric Provencher, "Rethinking skills and prompts for GPT-6 Astra", OpenAI developer blog, 2026-09-11: developers.openai.com/blog/rethinking-skills-and-prompts-for-gpt-6-astra
- Codex source, openai/codex: codex-rs/exec/src/cli.rs (`--json`: "Print events to stdout as JSONL.") and codex-rs/utils/cli/src/shared_options.rs (`--worktree`)
