# KnoxQuest fullscreen book

## The four presets [OFFLINE-VERIFIED]

`FieldAtlas` uses the flat surfaces from Design Lab D and the typography and routing from C by default. [ADR-011](DECISIONS.md) records the font decision and the migration. Keep the [game UI rules](../.opencode/skills/pz-game-ui/SKILL.md) in effect on the graph, modal windows, settings, guide and HUD.

| Preset | Canvas / panel | Accent | Heading / body | Default edges |
| --- | --- | --- | --- | --- |
| `knox_native` | `#0E1012` / `#15171A` | `#E5B875` | PT Sans Narrow / IBM Plex Sans | Orthogonal |
| `ftb_tactile` | `#1B1D20` / `#26292D` | `#FFCB69` | Fira Sans | Bezier |
| `field_manual` | `#EEE4CD` / `#F7EED9` | `#893811` | PT Serif / PT Sans | Orthogonal |
| `tactical_slate` | `#18232E` / `#202E3A` | `#FFB345` | PT Sans Narrow / IBM Plex Sans | Orthogonal |

[theme.json](../mod/42/media/data/theme.json) supplies the base palette, color overrides, font assignments, geometry and motion. The renderer bakes headings at 26 px, Regular and Bold or SemiBold at 19 px, and secondary labels at 16 px. Each face uses 3×2 oversampling, horizontal pixel snapping and a separate digit range with fixed advances. The glyph ranges include U+0400–04FF, both forms of Yo, guillemets, em dash and ellipsis. Use the [font and license table](../mod/42/media/fonts/README.md) when packaging. Switch installed presets in Settings. Restart after changing font files or baking parameters.

Use the accent for selected controls, links, emphasized spans and unclaimed rewards. The renderer maps pack color markup to this accent. Chapter and zone tint fields remain readable for pack compatibility. Completion uses a check and calm green. Available and locked quests use a chevron and a lock in different neutral tones. The team color picker displays the actual roster colors. Core tests check 4.5:1 text and 3:1 control borders on the four opaque surfaces of each preset.

## Layout and navigation [OFFLINE-VERIFIED]

`FieldAtlas` draws in logical pixels through the isolated ImGui host. The 52 px strip holds the rail toggle, history arrows, group and chapter, claims, Teams, Smart Pin, search, filter, Guide, Settings and Close. Narrow windows use icons for secondary controls. The claim action skips choices. Teams shows invitations, members and personal titles after server sync. Only the owner can invite or remove members. Disbanding requires confirmation.

The pinned rail reserves 254 px. Hover the 18 px tab to reveal an unpinned rail over the graph. A 50 px row holds an item icon, chapter title and right-aligned completion count. The current row uses neutral fill and bold accent text. The rail footer tracks required quests in the current pack. More than eight chapters enable the chapter filter. Scroll with the wheel or drag the scrollbar.

Chapter selection clears the current quest. Search, description links, graph references and side lists open the target quest directly. Backspace, mouse buttons 4 and 5, and strip arrows navigate history. Ctrl+F searches EN and RU. Literal title matches precede fuzzy matches; Enter opens the first visible result. Esc dismisses the active sheet, text entry, HUD positioning or quest window before it closes the book. F9 toggles the book. Ctrl+R reloads data. Ctrl+Shift+D shows diagnostics and Copy ID. Only authorized players see completion and reset controls.

## Quest window [OFFLINE-VERIFIED]

The centered window measures up to 804 px across. Prerequisites and follow-up quests sit flush against the sides and scroll independently. Empty lists occupy no hit area. The header shows the emblem, title, state, subtitle or chapter, repeat interval or countdown, Pin and Close. `VISIT` and `DRIVE` show Map only with coordinates. Descriptions scroll independently and support [inline formatting and links](PACK_FORMAT.md#phase-26-extensions-offline-verified).

Tasks use 48 px square wells. Partial progress has a thin bar. Optional steps show the bonus on the same line. Item rewards use 52 px square slots with a plain count in the lower corner. XP appears beside the skill. Choose one entry per choice group. An accent outline, check and Selected label confirm the selection. Hover a table for entries and relative weights. Tooltips have 12 px horizontal padding and a 278 px wrap limit. Claims require a handshake and update on server replies.

## Settings [OFFLINE-VERIFIED]

Settings shows all four presets and lists emergency items only when a pack supplies them. The Guide explains states, controls, optional tasks, team rules and rewards.

`<cache>/KnoxQuest/prefs.json` stores `themePreset`, `uiScale` (0.85, 1, 1.15 or 1.25), `sidebarPinned`, `collapsedGroups`, `showLabelsMode` (`auto`, `always`, `hover`), `edgeStyle` (`bezier`, `orthogonal`, `straight`), `reducedMotion`, `lang` (`EN`, `RU`), `autoPinLimit` (default 5), `pinnedHudPos` (normalized `x`, `y`) and `pinnedHudVisible`. Legacy `x`, `y`, `enabled` values migrate on save. Pins, history, cameras, choices and preview progress are session-local.

## Canvas and HUD [OFFLINE-VERIFIED]

Drag or use WASD and arrows to pan. Wheel zoom anchors at the cursor. Home, Fit or a background double-click frames the chapter above the 52 px legend and zoom strip. At 100%, one world unit is 108 logical pixels. Below a 12 px radius, nodes become dots. Auto shows two-line labels above 52% zoom and on focus. Heart icons sit 2 px above center. Hover highlights the prerequisite chain and immediate children. Only item textures dim under filtering. Labels and edges keep opaque foreground colors. Tooltips wait 140 ms, offset 18 px on each axis and flip near screen edges. Reduced Motion removes easing and the 120 ms chapter fade.

Smart Pin adds available and unfinished quests in the current chapter up to `autoPinLimit` on request. Existing manual pins remain. To move the HUD, pin a quest, enable the HUD in Settings and select Drag pinned quests. Release to save or press Esc to cancel. With the book closed, the HUD and 3.6-second banners use the foreground draw list without creating interactive windows.

## Live acceptance [UNVERIFIED]

Retest first clicks, SP and MP cursor release and recapture, HUD click-through, FrameGen order and frame times on Arc B580 and GTX 1060. See [status](STATUS.md) for the scope of the native GL3 captures and the earlier PC #1 recording.
