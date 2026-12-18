---
name: astra-persistent-mode
description: Decide whether a task suits GPT-6.3 Astra Persistent mode, start it the right way, and write the brief with a time budget and checks. Use for long hard tasks that can check their own progress. Skip for everyday work.
---

# Persistent mode for Astra 6.3

OpenAI: "Persistent mode gives Astra more time to work on a single task than it would typically spend, even at `max` reasoning effort." In the API the deadline is 24 hours.

## Is it a fit?

OpenAI: it is "especially useful for tasks where the model can evaluate its own progress, such as refining a design, resolving scheduling conflicts, or testing a solution".
- Use it only with a verifier that can fail: a test, a constraint check or a measurable target Astra can run itself. If nothing can fail, Persistent mode has nothing to aim at.
- Skip it for quick scoped tasks and everyday work. OpenAI's launch page: "At medium effort, a setting people more commonly use for day-to-day work, GPT-6.3 Astra achieves the highest scores and the lowest cost per task across key benchmarks."
- Cost: Codex docs say "Persistent mode can use substantially more tokens on some tasks." The API docs say "Persistent reasoning can increase token usage and cost." Tell the user before you start.

## How to start

- Codex CLI 0.178.0 or newer: "run /goal on its own, then send your task. Use /persistent to toggle Persistent mode and Tab to steer the current turn, even while it sleeps." On the Codex GitHub repo (issue 68489), fcoury-oai adds: "Enter /goal by itself, then send just the task." and "When Persistent mode is available, `/goal <task>` is sent as ordinary text." Check your version with `codex --version`.
- Desktop app: "In the ChatGPT desktop app, go to Settings > General and turn on Persistent mode. This adds the infinity button (∞) to the model picker." Also: "When the app shows Resting, Codex is waiting between checks and uses no model tokens."
- API (Responses API, beta): "set `reasoning.experimental.persistent.deadline` to `"24h"`, the only supported value. Include the hosted `clock` tool and leave reasoning effort unset."
  - "You can use a fixed reasoning effort or persistent reasoning, but not both in the same request."
  - "time spent in the queue counts towards the deadline you set"
  - "you should repeat the original `reasoning` settings and `tools`, including `clock`, on each continuation."
  - "Steering messages that are sent mid-turn don't extend the deadline."

## Procedure

1. Confirm the task has a self-check. If not, write one first (a test, a script, a number to hit).
2. Fill the template below. Give a time budget in plain words.
3. Start Persistent mode, then send the brief.
4. Read the progress updates. Steer only if the direction is wrong.

## Brief template

```md
Goal:
<one concrete result or artifact>

Context:
<files, data, links>

Constraints:
- <scope limits, files and systems not to touch>

Done when:
- <measurable condition>

Time budget: Work on this for <N>h to get the best possible result you can achieve.

Verify: <the check to run>. After each change, run it, record the result, watch for regressions, and fix.

Approach: change your approach within the task scope and continue unless a real blocker requires stopping.

Updates: aim to send a brief commentary update roughly every 60 seconds.
```

## Don't

- Don't use Persistent mode when nothing can check progress.
- Don't combine it with a fixed reasoning effort in the same request.
- Don't use it for small tasks.
- Don't skip the scope limits. Astra 6.3 may "continue past warnings or take actions beyond what the user had asked it to do".
- Don't expect a mid-turn steering message to extend the deadline.
- Don't hide the cost. Tell the user it can increase token usage and cost.
