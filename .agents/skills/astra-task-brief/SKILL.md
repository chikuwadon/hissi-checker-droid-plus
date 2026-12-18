---
name: astra-task-brief
description: Turn a rough request into a brief for GPT-6.3 Astra with Goal, Context, Constraints, Done when, a proof command and blocker rules. Use before a non-trivial coding task. Skip for one-line fixes.
---

# Write the task brief for Astra 6.3

Codex best practices: "A good default is to include four things in your prompt:" Goal, Context, Constraints, Done when.
OpenAI's prompting guide: "For GPT-6.3 Astra, describe the result you need, how to verify it, and which decisions the model can make on its own."
OpenAI on reasoning models: they "usually work best when you give them a clear goal, strong constraints, and an explicit output contract without prescribing every intermediate step."

Codex docs: "Starting in 0.176.0, the default list includes only names and locations." The model sees skill names, not their descriptions, so call this skill by name: `$astra-task-brief ...`.

## Procedure

1. Read the rough request. Look in the repo for the files, errors and commands it refers to. Do not make up details.
2. Write the four parts:
   - Goal: the result the user wants, in one or two sentences. Describe the result, not the steps.
   - Context: relevant files, folders, error messages, links, examples.
   - Constraints: what must not change, scope limits, conventions, forbidden actions, and the decisions the model may make on its own.
   - Done when: observable conditions that mean the work is finished. Use numbers where you can (size, time, count).
3. Add a proof command: how Astra can check the result itself (a test, a command, a measurable number). OpenAI: "define how to verify the result and give the model room to try different approaches."
4. Add the blocker rules (below).
5. If the work is a judgment call, ask for the judgment first. Example: "what is the best structure, and why? Then build it."
6. Print the brief before you start, even a short one. Ask only about gaps that change the result and that the repo can't answer. If nobody can answer (a non-interactive run such as `codex exec`), write your assumptions into the brief and continue. Then run it.

## Template

```md
Goal:
<the result, 1-2 sentences>

Context:
- Files / folders: <paths>
- Errors / links: <paste>

Non-goals:
- <what this task will not do>

Constraints:
- Do not touch: <paths, systems>
- Keep: <conventions, formats>
- You may decide: <choices you can make without asking>
- Scope: only what is listed above

Done when:
- <observable condition, with a number if possible>
- <observable condition 2>

Proof command: <the command that shows Done when is true>

Output: <what to hand back: diff, file, short report>

If blocked:
- Change your approach within the task scope and continue.
- If the blocker affects only part of the work, finish the rest and report the blocked part.
- Ask before substituting a different result than the one requested.
```

## Notes

- A brief for writing (email, post) also states the audience and purpose. OpenAI: "Distinguish between context that helps you write and information that belongs in the communication."
- Long unattended work is a different case. Use $astra-persistent-mode.
- For big or vague work, Codex best practices suggest Plan mode (`/plan` or Shift+Tab) and "Ask Codex to interview you". Use $astra-spec-first.

## Don't

- Don't prescribe every intermediate step.
- Don't write "run the tests" as boilerplate. Name the specific check that proves Done when.
- Don't add a rule to stop and ask after the first step. OpenAI's blog: "A requirement to stop for review after the first implementation will pull the model toward an earlier stopping point".
- Don't leave scope open. Astra 6.3 may "continue past warnings or take actions beyond what the user had asked it to do", so list what it must not touch.
- Don't invent files, errors or numbers that are not in the request or the repo.
- Don't silently pick one reading of an ambiguous input (for example "1,234" as 1234 or as 1.234). Name the choice in the brief and in the final report.
- Don't raise reasoning effort instead of fixing the brief.
