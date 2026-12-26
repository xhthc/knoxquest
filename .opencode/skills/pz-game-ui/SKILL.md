---
name: pz-game-ui
description: Design and check Project Zomboid ImDrawList quest graphs, chapter lists, inventory slots, quest windows and HUD text.
---

# Project Zomboid game UI

Start with the player's next action. Keep the chapter, its prerequisites and the reward easy to find. Use the existing ImGui host and `ImDrawList`. Draw links behind nodes and clip the graph to its viewport. Keep hit targets aligned with the drawn bounds after scaling.

## Type and state

- Use at most two typefaces. Load real Regular and Bold or SemiBold Cyrillic TTF files under SIL OFL-1.1. Check the source, license and glyphs, including both forms of Yo. No synthetic bold or thin, single-weight Inter-Regular SaaS styling.
- Set `OversampleH=3`, `OversampleV=2` and `PixelSnapH=true` on each `ImFontConfig`. Bake the sizes you draw. Measure with the same font and size, align baselines, and right-align numeric columns. Use tabular figures for changing counts.
- Use weight, size, position, plain text color and the node or icon to show status. No badges, chips, pills or capsule tags, including for statuses, repeat rules, counts or XP. Write `+50 XP` on the line it belongs to.
- Use one accent for reward-ready and selected states. Distinguish the reward with a gift icon or verb and selection with an outline. Locked nodes use a muted neutral and lock, available nodes a bright neutral, completed nodes a calm green and check. Never rely on color alone.

## Geometry and contrast

- Use a strict grid with shared gutters, row heights and icon centers. Snap hairlines to physical pixels. Keep corner radii at 0–3 px. Make item slots square and tactile with a recessed 1 px bevel or hairline. Preserve texture proportions. Reserve a clear lower corner for the raw count, with no background shape.
- Use flat, opaque surfaces. No glowing dots, pulses, row/card/zone edge accent bars, emoji, decorative gradients, glass or ubiquitous shadows.
- Meet WCAG AA or better: at least 4.5:1 for normal text and 3:1 for large text, meaningful graphics and control boundaries against adjacent surfaces. Check muted labels and selected controls too.

Inspect native GL captures of the graph and quest window at actual size. Check long Russian names, item counts, links, focus and reward choices. Report clipping, fallback glyphs and contrast misses first. Tag offline evidence `[OFFLINE-VERIFIED]`; leave untested in-game behavior `[UNVERIFIED]`.
