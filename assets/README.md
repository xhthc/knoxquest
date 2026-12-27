# KnoxQuest Brand Assets

Clean-room open-source identity for **KnoxQuest** (`xhthc/knoxquest`), built around the **Knox Field Stencil** mark: flat vector geometry, single-accent discipline, and WCAG AA+ legibility from `16 px` favicons and `268 px` Steam Workshop tiles up to repository headers.

## Tracked Vector Sources

| File | ViewBox | Purpose |
| --- | --- | --- |
| [`logo.svg`](logo.svg) | `256 × 256` | Standalone **Knox Field Stencil** mark (single `<path>`, `0` strokes, `0` live text, `svg_audit` `100/100`) |
| [`wordmark.svg`](wordmark.svg) | `1144 × 256` | Horizontal **`[Mark]  KnoxQuest`** lockup with outlined vector letterforms matched to the mark's optical weight (`svg_audit` `100/100`) |
| [`github_banner.svg`](github_banner.svg) | `1280 × 360` | Matte dark editorial repository header with outlined wordmark, subtitle, plain-text metadata, and a quiet stencil echo |

## Palette (Single-Accent System)

| Role | Hex | Contrast on `#0E1012` | Usage |
| --- | --- | --- | --- |
| Obsidian Canvas | `#0E1012` | — | Matte dark grounds and editorial surfaces |
| Warm Sand-Gold (Accent) | `#D8B663` | `9.80:1` (AAA) | Primary mark fill and single focal accent |
| Off-White Ink | `#ECEAE4` | `15.85:1` (AAA) | `KnoxQuest` wordmark and reversed 1-color dark-surface cut |
| Secondary Neutral | `#C6C9D0` | `11.50:1` (AAA) | Banner, social card, and Workshop subtitles |
| Muted Neutral | `#9CA2AD` | `7.43:1` (AAA) | Plain-text metadata |
| Monochrome Dark Cut | `#111316` | `16.91:1` on `#F5F4F0` (AAA) | Single-color dark cut for white or light paper backgrounds |

## Usage Rules

- **Light backgrounds:** `logo.svg` (`#D8B663`) and `wordmark.svg` (`#D8B663` + `#ECEAE4`) are tuned for matte dark grounds (`#0E1012` / `#15171A`). On white or light paper surfaces, switch the entire mark and wordmark to single-color dark obsidian (`#111316`).
- **Clear space & scale:** preserve at least `1/8` of mark width around `logo.svg` (matching the built-in `24 u` margin). Verified down to `16 × 16 px` in accent, reversed `#ECEAE4`, and monochrome `#111316`.
- **Flat craft:** keep layouts free of capsule badges, status dots, colored edge stripes, drop shadows, emoji, and decorative gradients. Live in-game screenshots sit cleanly as-is inside `1 px` neutral frames.
- **Trademark safety:** KnoxQuest is an independent open-source project with no affiliation to FTB Team.

## Rendering Local Previews (Gitignored)

All binary PNG and GIF outputs write strictly to gitignored `build/motion_lab/`:

```powershell
python scripts/render_brand_assets.py --skip-gif
# Or composite a custom English in-game screenshot:
python scripts/render_brand_assets.py --screenshot path/to/en_capture.png --skip-gif
```

Outputs under `build/motion_lab/brand/`:
- `github_banner.png` (`1280 × 360`)
- `github_social_1280x640.png` (`1280 × 640` — asymmetric editorial card with active English quest graph)
- `workshop_poster_512.png` (`512 × 512` — header-first Steam Workshop cover)
- `workshop_thumb_268.png` (`268 × 268` — Steam Workshop grid legibility check)

## Curated Screenshots (`assets/screenshots/`)

All committed captures are lossless `1920 × 1080` PNGs generated from built-in `vanilla_b42` and `starter_pack` content only (no private packs, personal paths, or server names).

| File | Language | Source Pack | Shows |
| --- | --- | --- | --- |
| [`screenshots/graph_overview.png`](screenshots/graph_overview.png) | RU | `starter_pack` | Quest graph with completed/available nodes, colored chapter groups, and reward toast countdown |
| [`screenshots/quest_modal.png`](screenshots/quest_modal.png) | RU | `vanilla_b42` | Quest modal with task row, four reward stacks, claim button, and prerequisite wing |
| [`screenshots/item_inspector_craft.png`](screenshots/item_inspector_craft.png) | RU | `vanilla_b42` | Built-in Item Inspector *How to Craft* tab (`Plank`) |
| [`screenshots/item_inspector_loot.png`](screenshots/item_inspector_loot.png) | RU | `vanilla_b42` | Built-in Item Inspector *Where to Find* tab (`Can Opener` loot weights and quest hint) |
| [`screenshots/edit_mode.png`](screenshots/edit_mode.png) | RU | `vanilla_b42` | Main Menu Edit Mode with zones, toolbar, `+ New Pack`, and full Day One graph |
| [`screenshots/import_export.png`](screenshots/import_export.png) | EN | `vanilla_b42` | Import / Export dialog (`.zip` pack/mod archives and `KXQ1:` clipboard codes) |
