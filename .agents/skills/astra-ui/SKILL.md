---
name: astra-ui
description: Build UI with GPT-6.3 Astra the way OpenAI's build-web-apps plugin does it. Concept image first, a small design system, code that matches it, then a check in the built-in browser on desktop and mobile with a fidelity ledger. Use for new pages, screens and redesigns.
---

# Build UI that matches the concept

OpenAI's frontend blog (written for GPT-5.4): "When prompts are underspecified, models often fall back to high-frequency patterns from the training data." So give Astra a concept and a design system, then make it check the render against them.

This skill follows OpenAI's build-web-apps plugin (MIT). Install it with `/plugins` in Codex if you want its full skills.

Codex shows the model only skill names, so call this skill by name: `$astra-ui ...`.

## 1. Concept first

frontend-app-builder: "Use Image Gen for the visual concept unless the user explicitly opts out". Then: "Once accepted, the concept is a production design spec. No creative liberties during implementation".

If the look is still open, ask for a few options before you pick one:

```text
Make 3 visual concepts for the pricing page with Image Gen. Use our real copy and product names. Show desktop and mobile. Don't write code yet. I will pick one.
```

## 2. Design system before code

frontend-app-builder: "Before coding, build a small design system from the accepted image: tokens, typography, component families, variants, spacing, icon treatment, and container rules."
OpenAI's frontend blog (GPT-5.4): "Define your design system and constraints upfront (i.e., typography, color palette, layout)."

Defaults to avoid, from the same blog:
- "Use expressive, purposeful fonts and avoid default stacks (Inter, Roboto, Arial, system)."
- "Cards: Default: no cards."
- "avoid purple-on-white defaults. No purple bias or dark mode bias."

The plugin also calls a hero eyebrow, kicker, badge or pill "prohibited by default", and avoids nested cards and default bento grids.

```text
Concept 2 is accepted. Before coding, write the design system from it: tokens, typography, component families, variants, spacing, icon treatment, container rules. Show it to me as a short list.
```

## 3. Build

- frontend-app-builder: "Do not replace concept assets with rough CSS drawings, generic gradients, placeholder SVGs, or stock-like crops."
- Use real copy and real product context, not filler text.
- Blog: "Keep fixed or floating UI elements from overlapping text, buttons, or other key content across screen sizes."
- Motion: "Add motion only where it supports the design. Respect accessibility and `prefers-reduced-motion`." Two or three motion ideas per page are enough. For real animation work, use $astra-motion.
- Effort. Blog (GPT-5.4): "low and medium reasoning levels often lead to stronger front-end results". This repo's profile already uses medium.

## 4. Check in a real browser

frontend-app-builder: "Verify in the Browser plugin / built-in browser first. Use Playwright Chromium only when Browser/IAB is unavailable or unreliable, and state the fallback reason." The built-in browser is in the Codex app, not in Codex CLI. In the CLI, use Playwright.

1. Sizes. "Check desktop, current browser viewport, and a mobile-sized viewport." frontend-testing-debugging: "Check the first viewport before scrolling, plus desktop and one mobile-sized viewport when practical."
2. Basics, from frontend-testing-debugging: no blank page, no framework error overlay, no console errors, a screenshot as evidence. Keep temporary test scripts outside the repo.
3. Compare. "Final handoff is blocked until you use `view_image` on both the accepted concept and the latest browser screenshot."
4. Write a fidelity ledger with at least five comparison points. Each row has the mismatch, the concept evidence, the render evidence and the fix.
5. Blog test for images: "If the first viewport still works after removing the image, the image is too weak."

```md
| # | Mismatch | Concept | Render | Fix |
|---|---|---|---|---|
| 1 | <what differs> | <what the concept shows> | <what the screenshot shows> | <change made> |
```

Paste this at the end of a UI task:

```text
Open the page in the built-in browser (in Codex CLI, use Playwright). Screenshot the first viewport on desktop and on a mobile-sized viewport. Check the console and for an error overlay. Use view_image on the accepted concept and on the latest screenshots, then write a fidelity ledger with at least five points: mismatch, concept, render, fix. Fix the mismatches and repeat once.
```

## 5. Fix with screenshots

From Codex's prompting docs:
- "Point out the area that matters instead of relying on the image alone."
- "Include behavior the image doesn't show in text, such as hover states, validation rules, or keyboard interactions."
- Change in small steps: ask it to "Propose 2-3 styling improvements", then say "Change only the header".

Afterlight write-up: "Then ask it to save the view and repeat the same movement after the fix."

```text
In this screenshot the pricing cards overlap the footer on mobile (top right). Fix only that. Then reload at the same size, take a new screenshot, and compare it with the concept using view_image.
```

## 6. Old frontend prompts

OpenAI's GPT-6.3 Astra guide: "Try removing broad instructions about formatting, coding style, and frontend design one at a time." Use $astra-tune-instructions for that.

## Don't

- Don't code a new page before a concept is accepted, unless the user opts out.
- Don't take creative liberties once the concept is accepted.
- Don't replace concept assets with CSS drawings, gradients or placeholders.
- Don't skip the mobile viewport.
- Don't hand off without `view_image` on the concept and the latest screenshot.
- In the Codex app, don't start with Playwright when the built-in browser works. If you fall back, say why.
- Don't add motion that is only decoration.

## Sources

- OpenAI plugins, build-web-apps (MIT), skills frontend-app-builder and frontend-testing-debugging: github.com/openai/plugins
- OpenAI frontend blog, written for GPT-5.4: developers.openai.com/blog/designing-delightful-frontends-with-gpt-5-4
- Codex prompting docs: learn.chatgpt.com/docs/prompting
- Afterlight write-up: developers.openai.com/blog/building-afterlight-with-astra
- GPT-6.3 Astra guide: developers.openai.com/api/docs/guides/latest-model/gpt-6.3-astra
