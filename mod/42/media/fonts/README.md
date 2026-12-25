# UI Fonts (`mod/42/media/fonts/`)

Place an **OFL-1.1** (or Apache-2.0) TrueType font with full Latin + Cyrillic glyph coverage (`U+0020..U+00FF`, `U+0400..U+04FF`) here for local testing and release packaging.

## Rules

- **NEVER** commit proprietary game fonts or unverified font binaries (`*.ttf` and `*.otf` are gitignored by default).
- **Selected primary font (`ADR-004`):** **Inter** (SIL OFL-1.1, e.g. `Inter-Regular.ttf` placed here or renamed to `ui-regular.ttf`) — crisp Latin + Cyrillic (`U+0400..U+04FF`, `ё/Ё`, `«»—…`) legibility at 13–20 px.
- **Optional alternative:** **Noto Sans** (SIL OFL-1.1) — broad Cyrillic + symbol coverage.
- Download only from official upstream GitHub/Google Fonts releases with verified `OFL.txt`, and include `OFL.txt` when packaging releases.
- Client ImGui font atlas configuration must build glyph ranges using `ImFontGlyphRangesBuilder` (`getGlyphRangesDefault()` + `getGlyphRangesCyrillic()`).
