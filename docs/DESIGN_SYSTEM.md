# KnoxQuest fullscreen book

## Design studies [OFFLINE-VERIFIED]

The sections below describe the shipping book. Use [pz-game-ui](../.opencode/skills/pz-game-ui/SKILL.md) for new studies. Phase 4 keeps the installed typeface and theme while the owner compares four designs. No study changes ADR-004 or the client JAR.

`DesignLabRenderer` runs separately with the local game directory and an optional UTF-8 translation file. It reads vanilla textures in memory. The local `build/design_lab/` directory holds fonts, licenses, sources, Russian labels and two comparison sheets. Read each sheet left to right: Fira Sans, PT Serif with PT Sans, PT Sans Narrow with IBM Plex Sans, then PT Sans. Each view is 1920 × 1080. The studies are static; test input and scaling in the book itself [UNVERIFIED].

## Layout and navigation [OFFLINE-VERIFIED]

`FieldAtlas` draws in logical pixels through the isolated ImGui host. The 42 px strip holds the rail toggle, back and forward, chapter title and group, Collect All, Teams, Smart Pin, search, filter, Settings, Guide and Close. Collect All counts non-choice claims. Teams shows incoming invitations, the roster and personal titles after server sync. Only the owner sees invitation and removal controls. Disbanding requires confirmation. The filter dot indicates a selection other than All. The zoom controls sit at the bottom right with 33 px targets.

The pinned rail reserves 224 px. Unpinning returns the entire viewport width to the graph. Hover the 18 px tab to slide the rail over it. Each 46 px chapter row has a 20 px icon, a count, a 2 px progress bar and an amber dot for pending rewards. A 3 px accent marks the current chapter. The footer tracks required quests in the current pack. More than eight chapters enable the chapter filter. Scroll with the wheel or drag the scrollbar.

Chapter selection clears the current quest. Search, description links, graph references and side lists open the target quest directly. Backspace, mouse buttons 4 and 5, and strip arrows navigate history. Ctrl+F searches EN and RU. Literal title matches precede fuzzy matches; Enter opens the first visible result. Esc dismisses the active sheet, text entry, HUD positioning or quest window before it closes the book. F9 toggles the book. Ctrl+R reloads data. Ctrl+Shift+D shows diagnostics and Copy ID. Only authorized players see completion and reset controls.

## Quest window [OFFLINE-VERIFIED]

The centered window measures up to 736 px across and hides empty side lists. Height follows content within the viewport. The header includes an emblem, title, status, subtitle or chapter, optional repeat badge, Pin and Close. A fine green outline and a check indicate a pinned quest. `VISIT` and `DRIVE` show Map only with coordinates. Descriptions scroll independently and support [inline formatting and links](PACK_FORMAT.md#phase-26-extensions-offline-verified).

Tasks use 38 px wells and 6 px progress bars. Active Check and Submit buttons use the primary accent. Without a handshake the top strip explains preview mode and disables actions. Optional steps mark their bonus in gold. Rewards use 52 px slots with a type strip and a value badge. Choose one entry per choice group. A gold outline, check and Selected label confirm the selection. Hover a table for entries and relative weights. Tooltips use the measured width with 12 px horizontal padding per side and a 278 px wrap limit. Claims update on server replies.

## Themes and settings [OFFLINE-VERIFIED]

[theme.json](../mod/42/media/data/theme.json) supplies the base `palette`, named `presets` that override individual colors, typography, geometry and motion. The primary font is Inter Regular with Cyrillic glyphs. Default sizes are 16 px for body text, 21 px for headings and 14 px for labels. Restart the game after changing the font.

| Preset | Canvas | Panels | Accent | Available |
| --- | --- | --- | --- | --- |
| `ftb_classic` (default) | `#14181F` | `#1C222C` | `#FFD16B` | `#83BAF6` |
| `knox_atlas` | `#101310` | `#1C201B` | `#E5A93C` | `#AFCA8F` |
| `blueprint` | `#071B33` | `#0C253F` | `#7CDBFF` | `#7CDBFF` |

The default palette uses emerald `#45DB98` for claimed quests and gold `#FFC34C` for pending rewards. The Guide explains states, controls, optional tasks, team rules and rewards. Settings lists emergency items only when a pack supplies them.

`<cache>/KnoxQuest/prefs.json` stores `themePreset`, `uiScale` (0.85, 1, 1.15 or 1.25), `sidebarPinned`, `collapsedGroups`, `showLabelsMode` (`auto`, `always`, `hover`), `edgeStyle` (`bezier`, `orthogonal`, `straight`), `reducedMotion`, `lang` (`EN`, `RU`), `autoPinLimit` (default 5), `pinnedHudPos` (normalized `x`, `y`) and `pinnedHudVisible`. Legacy `x`, `y`, `enabled` values migrate on save. Pins, history, cameras, choices and preview progress are session-local.

## Canvas and HUD [OFFLINE-VERIFIED]

Drag or use WASD and arrows to pan. Wheel zoom anchors at the cursor. Home, Fit or a background double-click frames the chapter. At 100%, one world unit is 108 logical pixels. Below a 12 px radius, nodes become colored dots. Labels wrap to two lines and fade with zoom in Auto mode. Arrows intersect the same unit outlines used to draw the nodes. Heart icons sit 2 px above center. Hover highlights the prerequisite chain and immediate children. Tooltips wait 140 ms, offset 18 px on each axis and flip near screen edges. Reduced Motion removes pulses, easing and the 120 ms chapter fade.

Smart Pin adds available and unfinished quests in the current chapter up to `autoPinLimit` on request. Existing manual pins remain. To move the HUD, pin a quest, enable the HUD in Settings and select Drag pinned quests. Release to save or press Esc to cancel. With the book closed, the HUD and 3.6-second banners use the foreground draw list without creating interactive windows.

## Live acceptance [UNVERIFIED]

Retest first clicks, SP and MP cursor release and recapture, HUD click-through, FrameGen order and frame times on Arc B580 and GTX 1060. Local GL3 screenshots use test icons. See [status](STATUS.md) for the scope of the earlier PC #1 recording.
