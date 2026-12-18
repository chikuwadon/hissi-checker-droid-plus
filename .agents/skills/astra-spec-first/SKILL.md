---
name: astra-spec-first
description: Plan a bigger build with GPT-6.3 Astra before writing code. Interview the user, write a short spec or PLANS.md, mock up UI as HTML, then build piece by piece. Use for new features, apps and UI. Skip for small fixes.
---

# Spec first, then build

Thariq Shihipar (OpenAI) on X: one-shotting a big build is still bad. Interview first, write a spec, make HTML mockups, then build piece by piece. OpenAI's Codex best practices back the same flow: Plan mode (`/plan` or Shift+Tab), "Ask Codex to interview you", and a PLANS.md for long work.

## Procedure

1. Interview. Ask the user the questions that change the result: who it is for, what done looks like, must-haves, non-goals, constraints (stack, files not to touch, deadlines). Ask in one batch, 5 questions or fewer, each with a suggested default. Don't ask what the repo already answers. If nobody can answer (a non-interactive run such as `codex exec`), don't stop: use the defaults, mark them "assumed" under Open questions, write the spec and the mockup, then stop before real code.
2. Spec. Write a short spec (or `PLANS.md` for long work) from the answers:

```md
# <feature>
Goal: <one or two sentences>
Users and use: <who, when>
Must have:
- ...
Non-goals:
- ...
Constraints: <stack, paths, things not to touch>
Done when:
- <observable condition, with the command or check that proves it>
Pieces (build order):
1. <smallest piece that runs on its own>
2. ...
Open questions:
- ...
```

3. Mockup for UI work. Before real code, make one static HTML file that shows the main screens with real-looking data. Let the user react to it. Change the spec if the mockup changes the plan.
4. Build piece by piece, in the spec's order. After each piece, run its check and show the result before starting the next one.
5. Keep the spec current. When a decision changes, update the spec in the same step.

## Don't

- Don't build the whole thing in one pass.
- Don't skip the interview when the request is vague.
- Don't ask questions the code or docs already answer.
- Don't start real UI code before the user has seen the mockup.
- Don't run a swarm of subagents for one build. Use subagents only for bounded, independent pieces.
