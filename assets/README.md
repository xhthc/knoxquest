# KnoxQuest Brand Assets

Clean-room open-source identity for **KnoxQuest** (`xhthc/knoxquest`), built around the **Knox Field Stencil** mark: flat vector geometry, single-accent discipline, and WCAG AA+ legibility from `16 px` favicons and `268 px` Steam Workshop tiles up to repository headers.

## Tracked Vector Sources

| File | ViewBox | Purpose |
| --- | --- | --- |
| [`logo.svg`](logo.svg) | `256 × 256` | Standalone **Knox Field Stencil** mark (single `<path>`, `0` strokes, `0` live text, `svg_audit` `100/100`) |
| [`icon.svg`](icon.svg) | `256 × 256` | Knox Field Stencil on a rounded obsidian square, shown at 136 × 136 in both READMEs |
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
- **Flat craft:** keep layouts free of capsule badges, status dots, colored edge stripes, drop shadows, emoji, and decorative gradients. Use a `1 px` neutral frame around screenshots.
- **Trademark safety:** KnoxQuest is an independent open-source project with no affiliation to FTB Team.

## Rendering Local Previews (Gitignored)

The preview script writes PNGs and GIFs to `build/motion_lab/`, which Git ignores:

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

## Offline screenshots

These twelve PNGs show the native KnoxQuest UI at 1920 × 1080. We captured each screen offline in English and Russian using only the public `vanilla_b42` and `starter_pack` quest packs.

| Screen | English | Russian |
| --- | --- | --- |
| Quest graph | [EN](screenshots/en/graph_overview.png) | [RU](screenshots/ru/graph_overview.png) |
| Quest details | [EN](screenshots/en/quest_modal.png) | [RU](screenshots/ru/quest_modal.png) |
| Item Inspector: How to Craft | [EN](screenshots/en/item_inspector_craft.png) | [RU](screenshots/ru/item_inspector_craft.png) |
| Item Inspector: Where to Find | [EN](screenshots/en/item_inspector_loot.png) | [RU](screenshots/ru/item_inspector_loot.png) |
| Edit Mode | [EN](screenshots/en/edit_mode.png) | [RU](screenshots/ru/edit_mode.png) |
| Import / Export | [EN](screenshots/en/import_export.png) | [RU](screenshots/ru/import_export.png) |

Keep PNG or WebP files directly in `screenshots/en/` or `screenshots/ru/`. Each file can be up to 600 KB, with a 3 MB limit across both folders. Keep personal paths and server names out of the screenshots.
