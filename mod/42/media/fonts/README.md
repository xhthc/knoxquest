# UI Fonts (`mod/42/media/fonts/`)

Place an **OFL-1.1** (or Apache-2.0) TrueType font with full Latin + Cyrillic glyph coverage (`U+0020..U+00FF`, `U+0400..U+04FF`) here for local testing and release packaging.

## Rules

- **NEVER** commit proprietary game fonts or non-redistributable system fonts (`*.ttf` and `*.otf` are gitignored by default).
- Recommended candidates (pending final selection in `docs/DECISIONS.md`):
  - **Inter** (SIL OFL-1.1) — crisp UI legibility at 13–18 px
  - **Noto Sans** (SIL OFL-1.1) — broad Cyrillic + symbol coverage
- When a release bundles an OFL font, include its original `OFL.txt` license file and update `THIRD_PARTY_NOTICES.md`.
- Client ImGui font atlas configuration must build glyph ranges using `ImFontGlyphRangesBuilder` (`getGlyphRangesDefault()` + `getGlyphRangesCyrillic()`).
