# Knox Field Atlas

## Layout [OFFLINE-VERIFIED]

`FieldAtlas` draws the book in logical pixels through the isolated ImGui host. The window fills the viewport, including an opaque first layer. The top strip is 46 px high. The 264 px chapter rail carries a compass needle, tracked group names, progress strips and a summary. The dossier uses up to 420 px. At narrow widths the filters share one cycling control and the rail yields space to the dossier.

## Palette [OFFLINE-VERIFIED]

Edit [theme.json](../mod/42/media/data/theme.json) and press Ctrl+R. The `palette` keys below accept RGB hex colors. Use opaque fills for the canvas and panels.

| Token | Color | Meaning |
| --- | --- | --- |
| `canvas_bg`, `canvas_center` | `#0E1115`, `#12161C` | Obsidian margins, slate center |
| `canvas_grid` | `#354251` | Minor grid, four-step major grid and margin ticks |
| `accent_primary`, `state_claimable` | `#E5A93C` | Brass selection, action and pending reward |
| `state_completed` | `#3EC47C` | Emerald check and completed routes |
| `state_available`, `state_in_progress` | `#5B8FD9` | Steel blue rim and progress arc |
| `state_locked` | `#7F8A99` | Padlock; use brighter `text_secondary` for labels |
| `warning` | `#D95B5B` | Data errors only |

## Canvas and input [OFFLINE-VERIFIED]

- Place tinted `zones` behind nodes. Use `edgeStyle` values `bezier`, `orthogonal` or `straight`. Focus follows every prerequisite and one generation of unlocks. Search accepts ordered character subsequences in either language, including task labels and item types.
- Shapes: `circle`, `square`, `rsquare`, `diamond`, `pentagon`, `hexagon`, `octagon`, `heart`, `gear`, `none`. `none` keeps the icon well. Double rims distinguish milestones and keys. Dashed rings mark optional routes. A chain badge points to a different chapter.
- Use Inter Regular (OFL), 16 px body, 21 px heading and 14 px labels. Load Latin and Cyrillic. Font changes take effect after restart. Each button has a fill, hairline outline, hover lift and press offset. Task wells measure 38 px; rewards use 48 px tiles.
- F9 toggles the book. Drag or use WASD/arrows to pan. Wheel zoom anchors at the cursor. Home or double-click fits a chapter. Ctrl+F opens search; Enter jumps to the first visible result. Esc dismisses the active panel first. Help toggles reduced motion. Ctrl+Shift+D gates diagnostics and simulated completion.

## Pinned quests and notifications [OFFLINE-VERIFIED]

Pin from the dossier, enable HUD, then open `?` and choose **Drag pinned quests**. Drag and release to save the position. Esc cancels. `<cache>/KnoxQuest/prefs.json` stores normalized position and visibility. Quest pins, preview progress and camera memory last for this client session. Closed-book rendering uses the foreground draw list only. An empty pin list hides the HUD. Completion banners fade after 3.6 seconds and yield to search and HUD positioning.

On large chapters Fit can zoom below 30%. Nodes with a radius below 12 px reduce to state-colored points; zoom in to restore the full outlines and badges.

## Live acceptance [UNVERIFIED]

Check atlas UVs, cursor capture, hotbar occlusion, HiDPI text and frame times on Arc B580 and GTX 1060 with Viewpoint. Offline ImGui draw data does not measure in-game frame ordering or GPU cost.
