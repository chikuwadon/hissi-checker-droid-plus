---
name: astra-motion
description: Make animation and video with GPT-6.3 Astra and check it frame by frame. Describe the movement, build a static frame first, render, look at the frames and the audio, compare with the reference, fix and repeat. Use for web animation, canvas or WebGL scenes and short videos.
---

# Make motion you have actually checked

OpenAI has no motion design guide. This skill combines the GPT-6.3 Astra guide's lines on motion, OpenAI's Afterlight write-up, and three plugins from github.com/openai/plugins: game-studio (OpenAI, MIT), hyperframes (HeyGen, Apache-2.0) and remotion (MIT). Install them with `/plugins` in Codex.

Codex shows the model only skill names, so call this skill by name: `$astra-motion ...`.

## 1. Describe the movement

OpenAI's GPT-6.3 Astra guide: "Describe how the animation should move. Specify that technologies like WebGL and Blender are examples, not requirements. If the model can inspect the rendered sequence, ask it to check the motion between frames."
The same guide warns against "flat 2D warping or morphing of ImageGen-generated images".

Say what moves, how far, how fast and in what order:

```text
Animate the hero. The logo rises 40px and fades in over 600ms with ease-out. Then the three cards slide in from the left, 120ms apart. WebGL and Blender are examples, not requirements: pick the simplest tool that gets this motion. Render frames at 0, 300, 600 and 900ms and check the motion between them.
```

## 2. Pick the tool

- Motion on a web page: CSS or a small animation library. frontend-app-builder: "Add motion only where it supports the design. Respect accessibility and `prefers-reduced-motion`."
- A video built from HTML: the hyperframes plugin.
- A video built in React: the remotion plugin.
- A game, canvas or WebGL scene: the game-studio plugin.

## 3. Static frame first

hyperframes: place every element where it should be at its most visible moment, and "Write this as static HTML+CSS first. No GSAP yet." Check that frame, then add the motion.

Rules from hyperframes that keep renders repeatable:
- No `Math.random()` or `Date.now()`. The same input must give the same frames.
- No infinite repeat (`repeat: -1`) in a rendered video.
- Never animate the same property from two timelines.

## 4. Render, look, compare, fix

1. Render the key frames (start, middle and end of each move) and a short video.
2. Look at every key frame with `view_image` and compare it with the reference or concept.
3. game-studio, game-playtest: "When the game is canvas or WebGL heavy, screenshots are mandatory because DOM assertions alone miss visual regressions."
4. Astra guide: "Astra works agentically to inspect different parts of a video file at varying frame rates." That works through the API. Codex CLI 0.178 has no direct video input, so extract timestamped frames (for example with ffmpeg) and name the moments to check.
5. Sound. In the API, OpenAI's video understanding docs say Astra can watch a video together with its audio track. Audio over 64 MiB is rejected with an audio_too_large error, so check long audio in parts.
6. Fix one thing, render the same frames again, compare again. Afterlight: "Then ask it to save the view and repeat the same movement after the fix."

Paste this at the end of a motion task:

```text
Render the key frames of each move and a short video. Look at each frame with view_image and compare it with the reference. Then extract timestamped frames around each move with ffmpeg, check them in order and list every jump, overlap or gap with its timestamp. Fix them, render the same frames again and compare.
```

## 5. Frame tests, Afterlight style

- Compare frames "with motion and grain turned off", so the same frame renders the same way every time.
- Headless frame timings "aren't hardware frame-rate benchmarks".
- "Browser playtesting still matters for shader compilation, GPU uploads, motion, and how the transition actually feels."

```text
Turn off motion and grain. Render frame 120 before and after your change and compare the two images. Then turn motion back on and play the scene in the browser to check how the transition feels.
```

## 6. Motion that helps

OpenAI's frontend blog (written for GPT-5.4): "Use motion to create presence and hierarchy, not noise." Its checklist for motion: "noticeable in a quick recording; smooth on mobile; fast and restrained; consistent across the page; removed if ornamental only".
game-studio, game-ui-frontend: "Prefer a few meaningful transitions over constant micro-animation." and "Reserve strong motion for state change, reward, danger, and onboarding."

## Don't

- Don't warp or morph an ImageGen image in flat 2D and call it animation.
- Don't use `Math.random()` or `Date.now()` in a rendered video.
- Don't loop forever in a video render.
- Don't animate one property from two timelines.
- Don't trust DOM checks for canvas or WebGL. Look at screenshots.
- Don't treat headless frame timings as real frame rates.
- Don't skip `prefers-reduced-motion` on the web.
- Don't send audio over 64 MiB in one piece.
- Don't call a render done before you looked at its frames and listened to its sound.

## Sources

- GPT-6.3 Astra guide: developers.openai.com/api/docs/guides/latest-model/gpt-6.3-astra
- Afterlight write-up: developers.openai.com/blog/building-afterlight-with-astra
- Video understanding docs: developers.openai.com/api/docs/guides/tools-video-understanding
- OpenAI plugins: github.com/openai/plugins (game-studio by OpenAI, MIT; hyperframes by HeyGen, Apache-2.0; remotion, MIT; build-web-apps by OpenAI, MIT)
- OpenAI frontend blog, written for GPT-5.4: developers.openai.com/blog/designing-delightful-frontends-with-gpt-5-4
