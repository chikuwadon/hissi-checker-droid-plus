---
name: astra-overnight
description: Run an overnight loop that pushes one number (speed, size, score). Each try is one commit on its own branch, kept if the number improves, reverted if not, logged in results.tsv, with no stops to ask. Use when a command prints the number. From Andrej Karpathy's autoresearch.
---

# Overnight loop for Astra 6.3

Adapted from Andrej Karpathy's [autoresearch](https://github.com/karpathy/autoresearch) `program.md` (MIT, per its README). His version tunes a model's training script. This one works for any project where one command prints one number.

Karpathy: "a user might leave you running while they sleep. If each experiment takes you ~5 minutes then you can run approx 12/hour, for a total of about 100 over the duration of the average human sleep."

## Is it a fit?

- Yes: one command prints one number, and you know which way is better. Test time, bundle size, a benchmark score, the pass rate of an eval set, page load time, memory use.
- Yes: one try takes minutes, not hours.
- No: "better" needs a person to judge, like a design or a text. Use `$astra-persistent-mode` with a brief instead.
- No: a try would touch anything outside the repo, like a real database, production, money or other people.

## Set up with the user (before the loop)

Agree on each item and put it in the brief below.

1. **Metric.** The exact command, the line it prints and the direction. Example: `npm run bench > run.log 2>&1`, then `grep "^score:" run.log`, higher is better.
2. **Files Astra may change.** Everything else is read-only.
3. **The judge is read-only:** the metric script, the tests it scores and their data. Karpathy's agent may not "Modify `prepare.py`. It is read-only." If Astra could edit the judge, the number would get better while the code doesn't.
4. **Time per try and a hard limit.** Karpathy: 5 minutes per run, and "If a run exceeds 10 minutes, kill it and treat it as a failure".
5. **A fresh branch** from a clean working tree: `git checkout -b astra-overnight/<tag>`. The branch must not exist yet.
6. **`results.tsv`** with a header row, left untracked by git. Tab-separated: Karpathy notes that "commas break in descriptions".
   ```
   commit	metric	seconds	status	description
   ```
7. **Budget:** a time budget for the night, and a requested token budget.
8. **No new packages,** and no network calls the project doesn't already make.

Then run the baseline. Karpathy: "Your very first run should always be to establish the baseline". Log it with status `keep` and description `baseline`.

## The loop

Repeat until the budget ends:

1. Check the branch and the last kept commit.
2. Make one change for one idea.
3. Commit it with a one-line message.
4. Run the metric command with all output going to `run.log`. Karpathy: "do NOT use tee or let output flood your context".
5. Read the number from `run.log`. No number means the try crashed: read the last 50 lines of `run.log`.
6. Add one row to `results.tsv`: commit, number, seconds, status (`keep`, `discard` or `crash`) and what you tried.
7. Better: keep the commit and build on it. Equal or worse: check the branch, HEAD and that there are no unrelated changes, then `git reset --keep` to the last kept commit.

- **Crash:** fix a typo or a missing import and run again. If the idea itself is broken, log `crash` and move on.
- **Over the hard limit:** kill the run, log `crash`, reset.
- **Simpler wins.** Karpathy: "A small improvement that adds ugly complexity is not worth it. Conversely, removing something and getting equal or better results is a great outcome". An equal number with less code: keep.

## Don't stop to ask

Karpathy: "do NOT pause to ask the human if you should continue." and "The human might be asleep". Out of ideas? Re-read the files in scope, combine two near misses, try a bolder change.

Stop only when:
- the time or token budget ends;
- the baseline itself fails, so there is nothing to compare against;
- every idea left needs something outside the agreed scope. Log it and skip it; don't work around it.

## Start it in Codex

- Codex CLI 0.178.0 or newer: run `/goal` on its own, then send the brief below. See `$astra-persistent-mode`.
- A budget written only in the prompt is advisory. To stop at a token budget, ask for one when you set the goal. Codex sets a goal token budget only when you ask for one, and the goal stops with the status `budget_limited` when it runs out.
- Tell the user before you start: a night of tries uses a lot of tokens.

## Brief template

```md
Goal: make <metric> <lower/higher> with the overnight loop from $astra-overnight.

Metric: `<command> > run.log 2>&1`, then `grep "^<name>:" run.log`. <Lower/Higher> is better.
May change: <files or folders>
Read-only: <metric script, tests, data> and everything not listed above.
Per try: about <N> min. Kill at <2N> min and log crash.
Branch: astra-overnight/<tag>, from a clean tree. Never push. Never touch <main branch>.
Log: results.tsv, untracked: commit, metric, seconds, status, description.
Time budget: until <time> (about <N> h).
Token budget: <N> tokens.
First run: the baseline, unchanged.
Keep a change only if the number gets better, or stays equal with less code. Otherwise check the branch and HEAD, then git reset --keep to the last kept commit.
Don't stop to ask if you should continue.
```

## In the morning

Report:
- The baseline and the best number, with the commit of the best.
- How many tries were kept, discarded and crashed.
- The changes that helped most, each with its number.
- `git diff --stat` from the start commit to the branch.

Then run the full test suite on the best commit, because the loop checked only one number. The user reviews and merges.

## Don't

- Don't edit the judge: the metric script, the tests it scores or their data.
- Don't push, merge or touch any branch except `astra-overnight/<tag>`.
- Don't run `git reset` on any other branch, and don't delete files you didn't create.
- Don't add packages or call new network services.
- Don't run it against production, real money or other people's data.
- Don't commit `results.tsv` or `run.log`.
