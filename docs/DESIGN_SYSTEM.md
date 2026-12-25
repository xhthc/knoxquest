# KnoxQuest Design System (Starter Contract for Astra Coder)

This document defines the visual language and ImGui rendering contract for **KnoxQuest**. All tokens are externalized in `mod/42/media/data/theme.json` and validated by `schemas/theme.schema.json`.

## 1. Visual Direction

- **Aesthetic:** Clean, tactical dark-slate progression board inspired by modern graph quest books — high legibility over dark surfaces, zero muddy textures, zero clutter.
- **Spatial Layout:**
  - **Left Rail (collapsible):** Chapter Groups & Chapters list with completion progress bars and unread/claimable counters.
  - **Center Canvas (`ImDrawList`):** Infinite pan/zoom 2D DAG with subtle dot/line grid, crisp dependency edges, and shaped quest nodes with item icons.
  - **Right Drawer (contextual, slides/opens on node selection):** Quest title, description, task checklist with progress bars / `Submit` action, reward cards with `Claim` / `Choice` picker, and optional Pin toggle.
  - **Top Utility Bar:** Pack title, search filter, `Claim All` badge (when > 0 claimable), Edit Mode toggle (SP/Admin only), and Close (`Esc` / keybind).

## 2. Dark Slate Color Palette (`theme.json`)

| Role | Token | Default Hex | Purpose |
| --- | --- | --- | --- |
| Canvas Background | `canvas_bg` | `#11151C` | Deep slate backdrop |
| Canvas Grid | `canvas_grid` | `#1B222E` | Subtle spatial reference grid |
| Panel Surface | `panel_bg` | `#171C26` | Chapter rail & detail drawer |
| Elevated Card | `panel_elevated` | `#202736` | Task rows, reward cards, hover states |
| Subtle Border | `border_subtle` | `#2B3447` | Hairline dividers |
| Strong Border | `border_strong` | `#3E4C66` | Focused containers / active selection |
| Primary Text | `text_primary` | `#E8EEF7` | Titles, main copy (high contrast > 11:1 on `panel_bg`) |
| Secondary Text | `text_secondary` | `#A7B4C9` | Descriptions, metadata (> 6.5:1 on `panel_bg`) |
| Muted Text | `text_muted` | `#6E7C94` | Locked hints, coordinates |
| Primary Accent | `accent_primary` | `#4EA1FF` | Selection ring, active links, primary buttons |

## 3. Node States & Visual Semantics

Every node must communicate its state via **color + border weight + icon/badge** (never color alone, for color-vision accessibility):

| State | Token | Default Hex | Visual Treatment |
| --- | --- | --- | --- |
| **Locked** | `state_locked` | `#3B4252` | Desaturated fill, dashed/dimmed incoming edges, subtle lock glyph |
| **Available** | `state_available` | `#4EA1FF` | Clean slate fill, crisp blue border |
| **In Progress** | `state_in_progress` | `#F59E0B` | Amber border + partial arc/progress bar beneath icon |
| **Claimable** | `state_claimable` | `#10B981` | Emerald border + subtle glow/pulse + corner reward dot (`!`) |
| **Completed** | `state_completed` | `#22C55E` | Solid green check badge + brightened completed outgoing edges |

## 4. Supported Node Shapes (`ImDrawList`)

All 6 shapes render cleanly with AA strokes and inner icon clipping:
- `rounded_square` (default — standard tasks)
- `circle` (optional / side tasks)
- `square` (industrial / building milestones)
- `hexagon` (chapter intro / major story milestones)
- `diamond` (gateways / boss or endgame milestones)
- `gear` (crafting / engineering / automation milestones)

## 5. Typography & Cyrillic Support

- **Font License:** SIL **OFL-1.1** (or Apache-2.0) only. Never ship proprietary fonts.
- **Glyph Ranges:** Must load **Basic Latin + Latin Supplement** (`0x0020..0x00FF`) AND **Cyrillic** (`0x0400..0x04FF`) via `ImFontGlyphRangesBuilder` (`getGlyphRangesDefault()` + `getGlyphRangesCyrillic()`), plus common punctuation (`·`, `—`, `…`, `×`, `→`).
- **Scale:** Base `15px`, Title `20px`, Node labels `13px`, scaled cleanly by `displayFramebufferScale` / window height (following Viewpoint's HiDPI-safe scaling pattern).

## 6. Motion, Glow & Accessibility Rules

- Subtle, purposeful motion only: hover scale (`1.06x`), smooth zoom/pan damping, and gentle claimable pulse (`1.2 Hz`, alpha-only glow).
- Honor `reduced_motion_default` (and user toggle): disables pulsing glow and snaps pan/zoom transitions.
- Minimum contrast target: WCAG AA (`>= 4.5:1` for body text, `>= 3:1` for interactive borders/icons).
- Keyboard ergonomics: `Esc` closes drawer then window; arrow/WASD pan (when no text input is focused); scroll wheel zooms around cursor.
