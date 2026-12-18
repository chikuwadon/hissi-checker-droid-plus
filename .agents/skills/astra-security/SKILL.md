---
name: astra-security
description: Find security holes and keep secrets away from Codex with GPT-6.3 Astra. Write SECURITY.md and a threat model, run a review, block .env with an opt-in permission profile, sandbox local MCP servers, use Auto-review instead of full access, and make risky commands ask first.
---

# Security reviews and secrets with Astra 6.3

OpenAI's Codex Security write-up: "`AGENTS.md` keeps shared engineering instructions that establish consistent expectations. `SECURITY.md` tells Codex how your organization wants that reality evaluated and reported. A threat model describes the security reality of the system."

Codex shows the model only skill names, so call this skill by name: `$astra-security ...`.

## 1. Write SECURITY.md and a threat model

Codex Security write-up: "a threat model would include details about assets, entry points, attacker-controlled inputs, trust boundaries, authentication assumptions, privileged operations, and risky components. Commit it as a separate file, `docs/security/threat-model.md`, so Codex Security can reference it during pull request reviews and security scans."
And: "If a threat model is not specified, Codex will regenerate the threat model for every security review." Their layout: SECURITY.md at the root, then docs/security/threat-model.md and docs/security/architecture.md.

Prompt to draft both (ours):

```text
Read the code and write docs/security/threat-model.md: assets, entry points, attacker-controlled inputs, trust boundaries, authentication assumptions, privileged operations and risky components. Mark every guess as a guess. Then write SECURITY.md: what counts as a finding here, how to rate severity, and what to ignore.
```

## 2. Run the review

Codex Security scan. The write-up passes its own context file to --knowledge-base; point it at the threat model you just wrote:

```shell
npx @openai/codex-security scan . \
  --knowledge-base docs/security/threat-model.md
```

For Codex Cloud reviews, commit the threat model and link it in the repository's Cloud settings.

In a Codex chat (ours):

```text
Review this diff for security issues. Use SECURITY.md and docs/security/threat-model.md. Findings first, by severity, each with file:line and how to show it fails. Then list what you did not check.
```

An empty findings list does not prove the code is safe when the review did not cover everything. Read the "did not check" list and cover those parts before you call it done ($astra-verify-done).

## 3. Keep secrets away from the agent (opt-in)

From "Inside the Codex sandbox":

```toml
# Use the dev profile by default.
default_permissions = "dev"

[permissions.dev]
# This is displayed when /permissions is run in the Codex CLI.
description = "Development with extra read-only protections."

# A profile can be derived from an existing profile.
# Profiles starting with ":" are provided by Codex.
extends = ":workspace"

[permissions.dev.filesystem]
"~/build-cache" = "write"

[permissions.dev.filesystem.":workspace_roots"]
".devcontainer" = "read"
".vscode" = "read"
"**/*.env" = "deny"
"secrets" = "deny"
```

- Same post: "Filesystem entries can grant read-only access (read), grant read and write access (write), or block access entirely (deny)."
- Put it in `~/.codex/config.toml`. To keep your current default, leave out the `default_permissions` line and pick the profile with `/permissions` when you need it.
- This repo does not turn it on for you. Our warning: a test or dev server that reads .env inside the sandbox stops working once .env is denied. Try it on one project first.

## 4. Sandbox local MCP servers

"For a stdio MCP server configured in config.toml, the Codex harness does not attempt to sandbox the command used to start the server. Codex cannot reliably infer which files or network services that server needs, so applying a default sandbox profile could break an otherwise valid configuration."
"To lock it down, we can define a permission profile named memory-mcp and then wrap the original npx command with codex sandbox --permission-profile memory-mcp to limit where the server can write and to prevent it from accessing the network:" First create `~/mcp-data` and cache the pinned npm package once, because the server then starts offline. Their example, with args on one line:

```toml
[permissions.memory-mcp.filesystem]
# Allow broad reads for Node.js/npm dependencies and configuration.
":root" = "read"
"~/.npm" = "write"
"~/mcp-data" = "write"

[permissions.memory-mcp.network]
enabled = false

[mcp_servers.memory]
command = "codex"
args = ["sandbox", "--permission-profile", "memory-mcp", "--", "npx", "--offline", "@modelcontextprotocol/server-memory@1.0.0"]

[mcp_servers.memory.env]
MEMORY_FILE_PATH = "~/mcp-data/memory.jsonl"
```

Do the same for each local MCP server: one profile, only the folders it needs, network off unless it needs the network. `-P` is the short form of `--permission-profile`.

## 5. Auto-review instead of full access

Auto-review docs: "To use Auto-review, set `approvals_reviewer = "auto_review"` with an eligible interactive approval policy, such as `approval_policy = "on-request"`."

```toml
approvals_reviewer = "auto_review"
approval_policy = "on-request"
```

- "With `approval_policy = "never"`, Codex doesn't send interactive approval requests to the reviewer."
- "ChatGPT plans exclude eligible Auto-review checks from Codex usage limits."
- "In the CLI, run `/approve` to open **Auto-review Denials**. Select one of the last 10 denials for the task to approve one retry of that exact action in the same context."
- To change the policy, copy all of it first. Docs: "Omitted rules drop out of the replacement."

## 6. Make risky commands ask first

Rules docs example, shortened (the full one also lists `match` and `not_match` test commands):

```python
prefix_rule(
    pattern = ["gh", "pr", "view"],
    decision = "prompt",
    justification = "Viewing PRs is allowed with approval",
)
```

"Codex scans `rules/` under every active config layer at startup, including ... the user layer at `~/.codex/rules/`. Project-local rules under `<repo>/.codex/rules/` load only when the project `.codex/` layer is trusted."

Write one `decision = "prompt"` rule for each command that must get approval first, such as `git push` or a deploy script (ours). A prompt can go to Auto-review instead of you. For a human yes every time, set `approvals_reviewer = "user"` with `approval_policy = "on-request"`. Test it before you trust it:

```shell
codex execpolicy check --pretty \
  --rules ~/.codex/rules/default.rules \
  -- gh pr view 7888 --json title,body,comments
```

## Don't

- Don't turn on the .env deny profile for every project before you check that the app still starts.
- Don't read an empty findings list as "secure" when the review covered only part of the code.
- Don't leave a stdio MCP server outside the sandbox. Wrap it with `codex sandbox`.
- Don't put real secrets in AGENTS.md, SECURITY.md or the threat model.
- Don't drop tests, branch protection or required approvals because Codex reviews the code. It is one more reviewer.

## Sources

- Codex Security write-up (Vanessa Sauter, 2026-11-23): developers.openai.com/blog/building-security-review-into-your-sdlc-with-codex-security
- Inside the Codex sandbox (Michael Bolin, 2026-11-18): openai.com/index/inside-the-codex-sandbox
- Auto-review docs: learn.chatgpt.com/docs/sandboxing/auto-review
- Rules docs: learn.chatgpt.com/docs/agent-configuration/rules
