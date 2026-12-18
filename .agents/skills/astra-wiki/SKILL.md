---
name: astra-wiki
description: Keep a project wiki in docs/wiki that Codex reads before a task and updates after it, so the next chat knows what this one learned. Use to set it up, file decisions and gotchas, answer from it, or check it for stale pages. Based on Andrej Karpathy's LLM Wiki idea.
---

# Project wiki for Astra 6.3

Based on Andrej Karpathy's [LLM Wiki](https://gist.github.com/karpathy/442a6bf555914893e9891c11519de94f) idea file. Its point: the model keeps a wiki of markdown pages up to date, so "The knowledge is compiled once and then *kept current*, not re-derived on every query." His gist is an idea, not code, and has no license. This skill is our own version of it for a code project.

A new Codex chat does not see earlier chats. Local memories, when turned on, carry only part of what they learned, so keep shared project knowledge in the repository. AGENTS.md holds the short hard rules. The wiki holds the rest: why things are the way they are, what broke before and how to run what. In his gist, AGENTS.md is the "schema" that tells the model how the wiki works.

## Layout

```
docs/wiki/
  index.md     one line per page: a link and a one-line summary
  log.md       append-only, newest entry at the bottom
  <topic>.md   one topic per page
```

Log entries start with a fixed prefix, as the gist suggests, so they are easy to grep:

```
## [2026-12-18] decision | Cache moves to SQLite
```

Entry types: `setup`, `decision`, `gotcha`, `howto`, `query`, `lint`.

Useful pages for a code project: how to run, test and release; the architecture on one page; decisions with the date and the reason; gotchas (what broke and the fix); words that mean something special in this project.

## Set up (once)

1. Create `docs/wiki/index.md` and `docs/wiki/log.md`.
2. Read the README, AGENTS.md, the build and test scripts and the recent commits. Write 3 to 5 starter pages: how to run, architecture, gotchas.
3. If the project's AGENTS.md doesn't mention the wiki yet, propose this line for it:
   ```
   - Read docs/wiki/index.md before you start. After work that changes how the project works, update the wiki with $astra-wiki.
   ```
4. Show the user the new pages and the diff before you commit.

## After a task (file it)

Ask one question: what did this task teach that the next chat would need?
- A decision and its reason: add it to the decisions page, with the date.
- Something broke and you found the fix: add it to gotchas.
- A new command or step: update the how-to page.

Update the page, update its line in `index.md`, and add one entry to `log.md`. If the task taught nothing new, skip it. Most small tasks add nothing.

## Answer from it (query)

Read `index.md` first, then only the pages you need. Say which page the answer came from. Karpathy: "good answers can be filed back into the wiki as new pages." If an answer took real work and will be asked again, file it as a page.

## Check it (lint)

Once a week, or when the user asks, look for what the gist lists: "contradictions between pages, stale claims that newer sources have superseded, orphan pages with no inbound links, important concepts mentioned but lacking their own page, missing cross-references". In a code project, stale means a command that no longer runs or a file that moved.

Fix what is clear, list the rest for the user, and add a `lint` entry to `log.md`.

## Rules

- The code and the tests win. If the wiki disagrees with them, fix the wiki.
- Never put secrets, keys, tokens, passwords or personal data in the wiki.
- One topic per page, kept short. Link to files by path instead of pasting code.
- Commit wiki changes together with the task they belong to.
- Karpathy on the schema: "You and the LLM co-evolve this over time as you figure out what works for your domain." Change the layout when the project needs it, and log the change.
