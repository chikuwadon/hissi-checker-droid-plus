---
name: astra-subagents
description: Run Codex subagents with GPT-6.3 Astra the way OpenAI documents it. Check that the work splits, give each agent one brief and its own files or worktree, wait for all, then merge on evidence. Use for parallel review, research or multi-part builds. Skip for one small change.
---

# Run subagents with Astra 6.3

OpenAI's GPT-6 Astra prompting guide: "The model may delegate less often than desired for your workflow. Specify when and how much it should use subagents for parallel work."
Codex docs: "subagent workflows consume more tokens than comparable single-agent runs." Delegate only when the split pays for that.

Codex shows the model only skill names, so call this skill by name: `$astra-subagents ...`.

## 1. Does the work split?

Delegate when:
- The task has "several parts that can move ahead independently" (OpenAI's GPT-6.2 Astra guide).
- The work is read-heavy. Codex docs: "use parallel agents for read-heavy tasks such as exploration, tests, triage, and summarization."
- You want a fresh reviewer who did not write the code.

Keep it in one agent when:
- It is one small change, or every step needs the result of the step before.
- Several agents would edit the same files. Codex docs: "Be more careful with parallel write-heavy workflows, because agents editing code at once can create conflicts and increase coordination overhead."

## 2. Plan the split before you spawn

1. Write one line per agent: its job, the files it may edit (or "read only"), and what it returns.
2. One writer per file. Readers can share files. Two writers on the same files run one after the other, or each in its own worktree (section 7).
3. Start with 2 to 4 agents. This is our default, not an OpenAI number. More agents means more tokens and more merging.
4. Say whether to wait. Codex docs: "A good subagent prompt should explain how to divide the work, whether Codex should wait for all agents before continuing, and what summary or output to return."
5. Model. Codex docs: "When the parent agent uses GPT-6.3 Astra or GPT-6.2 Sol, start with the same model and reasoning effort for its subagents."

## 3. Ask for it in plain words

Codex docs: "Ask for subagents or parallel agent work directly." Phrases that work: "spawn two agents", "delegate this work in parallel", "use one agent per point".

OpenAI's own example:

```text
Review this branch with parallel subagents. Spawn one subagent for security risks, one for test gaps, and one for maintainability. Wait for all three, then summarize the findings by category with file references.
```

A build split in the same shape:

```text
Spawn three agents. Agent 1 changes only server/. Agent 2 changes only web/. Agent 3 is read only and writes the test plan. Wait for all three, then merge, run the proof command once and report.
```

## 4. Give every agent a brief

Fill this in for each agent:

```md
Role: explorer, worker or reviewer
Goal: <one result>
Read: <files or folders>
Edit: <files it may change, or "read only">
You are not alone in this repo. Other agents work here at the same time. Do not edit, revert or reformat anything outside your Edit list.
Spawning: you may not spawn agents yourself.
Machine: run at most <N> builds or tests at once. Before you finish, stop the background jobs you started and delete your temp files.
Return: at most 15 lines. Findings with file:line, files changed, the command you ran and its result. No raw logs.
Done when: <observable condition>
```

Where the lines come from:
- Codex's own multi-agent prompt: "When spawning multiple agents, you must tell them that they are not alone in the environment so they should not impact/revert the work of others." and "you must tell them if they are allowed to spawn sub-agents themselves or not."
- OpenAI's GPT-6.2 Astra guide: "When several agents share the machine, ask each to consider how many builds or tests it needs to run at once" and "have each agent stop the background jobs it started and remove the temporary files it created".
- Codex docs: "Return summaries from subagents instead of raw intermediate output." The 15-line cap is ours.

"Read only" in a brief is a request, not a lock. Codex docs: "Subagents inherit the parent turn's current sandbox and approval settings", and custom instructions "don't create a separate read-only sandbox."

## 5. While they run

Codex's orchestrator prompt: "When you ask sub-agent to do the work for you, your only role becomes to coordinate them. Do not perform the actual work while they are working." and "If sub-agents are running, wait for them before yielding".
- Don't edit files an agent owns while it works.
- `/subagents` switches between this session's subagents.
- Astra prompting guide: "Messages that you send to other agents and your final answer may be read by a human, so ensure they are legible."

## 6. Merge on evidence

1. Read each summary. Check its evidence (file:line, command output) before you accept a claim. A claim with no evidence goes back to that agent, or you check it yourself.
2. If two agents touched the same file, re-read the final file and fix the overlap yourself.
3. Run the project's checks once, on the merged result. OpenAI's testing prompt: "Once those pass, broaden or repeat testing only when new changes, failures, or unresolved concerns justify it".
4. Review the merged diff with `/review`, then finish with $astra-verify-done.
5. Close agents you no longer need. Codex's prompt: "When you're done with a sub-agent, don't forget to close it".
6. Git, from the orchestrator prompt: "Do not amend a commit unless explicitly requested to do so." No `git reset --hard` or `git checkout --` unless the user approved it.

## 7. Parallel coding: worktrees

Codex best practices list this mistake: "Running live tasks on the same files without using Git worktrees". Codex docs on long work: "Run chats concurrently, but avoid letting two chats change the same files. Use worktrees to give parallel coding chats separate checkouts."
- In a chat: `/worktree` starts or continues the conversation in a new worktree.
- From a script: `codex exec --worktree "task"`.
- Fork a session into a worktree: `codex fork SESSION_ID --worktree`.
- In the Codex app: New chat, then Worktree.
- A worktree is a separate checkout. Files Git ignores (.env, local data) are not there until you copy them.
- Work that should go on while your computer sleeps goes to Codex cloud. Docs: "Each task has its own workspace and can keep working while your computer is asleep." From a script: `codex exec --cloud "task"` (Codex 0.175.0 and later).

## 8. Custom agents (optional)

Codex docs: "~/.codex/agents/ for personal agents or .codex/agents/ for project-scoped agents". Required: name, description, developer_instructions. Optional: model, model_reasoning_effort. If you leave them out, Codex takes them from the spawn call or the agent defaults first, then from the parent. A newly selected model may use its own default effort.

`.codex/agents/reviewer.toml`:

```toml
name = "reviewer"
description = "Read-only reviewer for a finished diff. Finds bugs, security risks and missing tests."
developer_instructions = """
Review only. Do not edit files.
Findings first, ordered by severity, each with file:line and how to show it fails.
If you find nothing, say so and name what you could not check.
Return at most 15 lines.
"""
```

Cap how many agents run at once in `~/.codex/config.toml`. 4 is our pick; OpenAI's examples use 6 and 8.

```toml
[agents]
max_concurrent_threads_per_session = 4
```

## 9. Let Astra delegate on its own (optional)

This repo's AGENTS.md keeps subagents to bounded, independent work. In a project where parallel work pays off, add OpenAI's line from the Astra prompting guide to that project's AGENTS.md:

```text
If at any point you can parallelize work by delegating tasks to another agent (no matter if you are the root or subagent), you should do so using collaboration tools if it could save time or improve quality.
```

## Don't

- Don't spawn agents for one small change.
- Don't let two agents edit the same file in one checkout.
- Don't do an agent's work yourself while it runs.
- Don't paste raw logs back into the main chat.
- Don't let a subagent spawn more agents unless its brief says so.
- Don't treat "read only" in a brief as a sandbox.
- Don't accept a claim without its evidence.
- Don't run the full checks once per agent. Run them once after the merge.

## Sources

- Codex docs, Subagents: developers.openai.com/codex/subagents
- OpenAI GPT-6 Astra prompting guide, bundled in openai/codex at codex-rs/skills/src/assets/samples/openai-docs/references/prompting-guide.md
- Codex prompts in openai/codex: codex-rs/core/templates/agents/orchestrator.md and codex-rs/core/templates/collab/experimental_prompt.md
- Codex best practices: learn.chatgpt.com/guides/best-practices
- Long-running work and worktrees: learn.chatgpt.com/docs/long-running-work and learn.chatgpt.com/docs/environments/git-worktrees
- Codex cloud: learn.chatgpt.com/docs/cloud
- OpenAI's GPT-6.2 Astra guide: learn.chatgpt.com/guides/prompting-gpt-6-2-astra
