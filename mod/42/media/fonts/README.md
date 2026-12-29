# Book fonts

Place the unmodified static TTFs and the full SIL OFL 1.1 texts together in `42/media/fonts/`. Use these upstream filenames. Keep binaries out of git and the JAR.

| Preset | Heading | Body and emphasis | License copies |
| --- | --- | --- | --- |
| `ftb_tactile` | Fira Sans Bold | `FiraSans-Regular.ttf`, `FiraSans-Bold.ttf` | `firasans-OFL.txt` |
| `knox_native`, `tactical_slate` | `PT_Sans-Narrow-Web-Bold.ttf` | `IBMPlexSans-Regular.ttf`, `IBMPlexSans-SemiBold.ttf` | `ptsansnarrow-OFL.txt`, `ibmplexsans-OFL.txt` |
| `field_manual` | `PT_Serif-Web-Bold.ttf` | `PT_Sans-Web-Regular.ttf`, `PT_Sans-Web-Bold.ttf` | `ptserif-OFL.txt`, `ptsans-OFL.txt` |

The first row covers the default book. Install all eight files for all four looks. When packaging from the local Design Lab, check each file against `build/design_lab/fonts/sources.txt` before copying. Upstream sources and credits are in `THIRD_PARTY_NOTICES.md`.

`theme.json` takes filenames relative to this directory. Use letters, digits, hyphens and underscores before `.ttf`. Restart after changing the files, sizes or font assignments. Switching installed presets takes effect in the open book.

The client uses the bold body face for missing headings, then falls back to another complete pair if necessary. Keep `Inter-Regular.ttf` and its `OFL.txt` for older installations. Without a usable pair or Inter, the book shows an English warning and uses ImGui's built-in font. The saved language survives the fallback.
