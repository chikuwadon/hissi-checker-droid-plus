---
name: astra-retro
description: Run a short retrospective when Codex makes the same mistake twice, then add or fix one short line in AGENTS.md. Use after a repeated mistake. Not for one-off errors or for rewriting the whole file.
---

# Retrospective after a repeated mistake

Codex best practices: "When Codex makes the same mistake twice, ask it for a retrospective and update `AGENTS.md`." Also: "A short, accurate `AGENTS.md` is more useful than a long file full of vague rules."

## Procedure

1. Confirm it is a repeat. Name both occurrences in one line each. If only one happened, stop and do nothing.
2. Find the cause in two or three sentences: missing context, a wrong command, an unstated convention, or an unclear Done when.
3. Check whether AGENTS.md already has a rule on it. If yes, fix or sharpen that line instead of adding a second one.
4. Write ONE short, concrete line that would have prevented both mistakes. Prefer a command or a path over general advice.
5. Show the diff of AGENTS.md. Back up the original first if the user has not committed it.
6. Check the file size. Codex reads 32 KiB by default (`project_doc_max_bytes`). If the file is near that, shorten older lines or move task-specific detail to a linked markdown file.
7. If the mistake belongs to one folder only, put the line in that folder's AGENTS.md. OpenAI: "Files closer to your current directory override earlier guidance because they appear later in the combined prompt."

## Rules that must never break

If one line in AGENTS.md is not enough (the same costly mistake keeps coming back), enforce it with a hook. Codex 0.173.0: "A failed `PreToolUse` check then prevents the tool from running."

## Don't

- Don't add a rule after a single mistake.
- Don't add more than one line per retro.
- Don't add vague rules such as "be careful" or "write good code".
- Don't touch files other than AGENTS.md.
- Don't put formatting and lint rules here. OpenAI suggests you "reserve formatting and lint checks for CI."
