# KnoxQuest fullscreen book

## The four presets [OFFLINE-VERIFIED]

Tactile Dark is the default in 1.0.4. Settings also offers Obsidian, Field Manual and Tactical Slate. Switching presets resets the edge style to the value below. Players can then change it independently. [ADR-017](DECISIONS.md#adr-017-default-book-theme-offline-verified) covers existing profiles.

| Preset | Canvas / panel | Accent | Heading / body | Default edges |
| --- | --- | --- | --- | --- |
| Tactile Dark (`ftb_tactile`) | `#1B1D20` / `#26292D` | `#FFCB69` | Fira Sans | Bezier |
| Obsidian (`knox_native`) | `#0E1012` / `#15171A` | `#E5B875` | PT Sans Narrow / IBM Plex Sans | Orthogonal |
| Field Manual (`field_manual`) | `#EEE4CD` / `#F7EED9` | `#893811` | PT Serif / PT Sans | Orthogonal |
| Tactical Slate (`tactical_slate`) | `#18232E` / `#202E3A` | `#FFB345` | PT Sans Narrow / IBM Plex Sans | Orthogonal |

[theme.json](../mod/42/media/data/theme.json) supplies the base palette, color overrides, font assignments, geometry and motion. The renderer bakes headings at 26 px, Regular and Bold or SemiBold at 19 px, and secondary labels at 16 px. Each face uses 3×2 oversampling and horizontal pixel snapping. All faces keep their natural digit widths. Measure counters with the face that draws them and align the right edges. The glyph ranges include Latin Extended-A (U+0100–017F), U+0400–04FF, both forms of Yo, guillemets, em dash and ellipsis. Use the [font and license table](../mod/42/media/fonts/README.md) when packaging. Switch installed presets in Settings. Restart after changing font files or baking parameters.

[UNVERIFIED] To supply missing CJK glyphs, place a licensed `fallback_cjk.ttf` in `media/fonts/`. The optional merge uses kana and characters from the dictionaries present when the atlas is built. Restart after adding translations. Unseen characters in live input, item names and later publications may need additional glyphs.

Use the accent for selected controls, links, emphasized spans and unclaimed rewards. The renderer maps pack color markup to this accent. Chapter and zone tint fields remain readable for pack compatibility. Completion uses a check and calm green. Available and locked quests use a chevron and a lock in different neutral tones. The team color picker displays the actual roster colors.

[OFFLINE-VERIFIED] `iconWellBg` fills quest nodes, the quest emblem, task and reward slots and inspector icons. In preset order the values are `#32363B`, `#1E2228`, `#FFF7E4` and `#2B3C4B`. Older themes fall back to `slot_bg`, which still fills text fields. Use a one-physical-pixel border on slots. Minimum text and strong-border contrast across five surfaces and four presets is 5.19:1 and 3.25:1. On icon wells alone the minima are 6.12:1 and 4.08:1. These measurements cover the palette only.

## Layout and navigation [OFFLINE-VERIFIED]

The first time you open the book, one page explains the current hotkey, quests, item lookup, teams and editing. **Open quest book** and Esc both save `welcomeSeen` in `KnoxQuest/prefs.json` under the game cache. Guide and Settings can reopen the page. A closed book still shows the usual HUD and notifications.

Each node limits its item to a centered square inside the silhouette. The heart's notch sets its upper bound. The link sits at the upper left, the lock or check at the upper right and the gift at the lower right. All three use a 16 px glyph and the same horizontal clearance on each side.

The book consumes the Escape press that closes it until release. A wheel event or a changed offset cancels queued emergency item presses. In solo play the Chat setting shows toasts and preserves the multiplayer preference. Render U+2192 in pack translations as `>` so the text fits the standard font ranges.

`FieldAtlas` draws in logical pixels through the isolated ImGui host. The canvas spans the viewport height. The right rail reserves 38 px for Collect rewards, Smart Pin and HUD visibility, Search, Teams, Filter and Guide. Emergency items, Settings, Edit and Close sit at the bottom. The main menu offers a local editor. In a world, the pencil appears after the server confirms edit access, including in SP. Until the handshake completes, SP and MP show distinct read-only warnings above the quest window's dim backdrop. Teams shows invitations, members and personal titles after sync. Only the owner can invite or remove members. Disbanding requires confirmation.

The pinned rail reserves 254 px. Hover the 18 px tab to reveal an unpinned rail over the graph. Rows shrink from 50 to 33 px to fit more chapters. Each holds a 20 px icon, title, optional gift and right-aligned count. Use the label face for long titles, with the full name on hover. Use neutral titles and the preset accent for selection and rewards. Keep authored color fields in the file. Map colored canvas labels and matching tags to the same accent. The footer tracks required quests in the current pack. More than eight chapters enable the chapter filter. Scroll with the wheel or drag the scrollbar.

Chapter selection clears the current quest. Search, description links, graph references and side lists open visible targets. Backspace, mouse buttons 4 and 5, and the chapter header arrows navigate history. Ctrl+F searches all loaded languages, descriptions, item types, IDs and tags. Use `#combat` for an exact tag. Enter opens the first result. Esc dismisses the active sheet, text entry, HUD positioning or quest window before it closes the book. F9 toggles the book by default. Settings also offers K, J, F8 and Home. The guide and Close tooltip show the current key. Double-click fits the chapter even when Home toggles the book. Ctrl+R reloads data. Ctrl+Shift+D shows diagnostics and Copy ID. Only authorized players see completion and reset controls.

## Edit mode [OFFLINE-VERIFIED]

The editor uses the same book, camera transforms, node shapes, fonts and texture cache. The 276 px chapter rail keeps the group buttons and both item editors in view. Right-click a group or chapter to change properties or order. The top row holds history, validation, draft and publication controls. An asterisk marks unsaved work. The bottom line identifies the pack and revision and reports validation errors.

Right-click a node or blank space for actions. Drag nodes by their centers, zones by their captions or lower-right handles, and unlocked labels by the text. Alt-drag empty space to select several nodes. Shift overrides the grid. The editor shows hidden nodes and lines so authors can repair inaccessible paths. Esc dismisses the active menu or inspector before leaving edit mode. Confirm before discarding a dirty draft.

## Quest window [OFFLINE-VERIFIED]

An all-optional task list shows **Complete 1 of N** in the heading and drops the optional note from each row. Automatic captions include action verbs, item filters and time windows even when a recipe name is available. Preserve specific instructions supplied by the author. A disabled crate menu entry tells the player to empty and unequip the crate first.

The centered window measures up to 804 px across. Prerequisites and follow-up quests sit flush against the sides and scroll independently. Each side can use up to 248 px. Below 200 px, omit the sprite and use the label face. A long title takes the second line in place of its chapter. Hover for both full names. At 1366 × 768 and 125%, each side has 152 logical pixels, including 108 for the title. Empty lists occupy no hit area. The header shows the emblem, title, state, subtitle or chapter, repeat interval or countdown, Pin and Close. `VISIT` and `DRIVE` show Map only with coordinates. Descriptions scroll independently and support [inline formatting and links](PACK_FORMAT.md#phase-26-extensions-offline-verified).

Tasks use 48 px square wells. Partial progress has a thin bar. Optional steps show the bonus on the same line. Item rewards use 52 px square slots. Fit the trimmed sprite inside the central 44 px square. Keep its aspect ratio. Draw counts above one over the bottom right corner with a one-pixel dark outline. XP appears beside the skill. Choose one entry per choice group. An accent outline, check and Selected label confirm the selection. Hover a table for entries and relative weights. Click it to browse the individual rewards. Claims require a handshake and update on server replies.

## Item inspection [OFFLINE-VERIFIED]

The item tooltip starts 14 px right and below the cursor. Flip each axis independently if the panel would cross the viewport margin. Its 392 px panel uses 14 px gutters and a bold item name. Shift, Edit Mode or Ctrl+Shift+D shows the full item type and raw loot keys. Show up to two distinct locations above a recipe with up to five inputs, or four locations without a recipe. Show attached fluids under the vessel, use each alternative's own quantity and separate unweighted generator hints from the weight bars. Long tips scroll within the viewport. Other tooltips retain the 278 px wrap limit.

Click an item or press R for crafting and loot. On choice slots, right-click to inspect and left-click to select. U opens uses. Text entry owns R and U while focused. Esc closes the inspector before its parent. The header has a 32 px icon and a Back button for nested items. Ingredient rows use 24 px sprites. Expand alternatives with the count button. The crafting pager adds a search field above eight recipes. The uses list always supports search. The loot tab shows the author's hint, distinct location names and exact weights. Scale bar length by `sqrt(weight / maximum)` without changing the displayed number.

Properties has one language selector, a plain completion percentage and an Add language button. Give each translated field the full form width. Show the English source in muted text below it when available. Right-click a task or reward item in the list to inspect it. Esc returns to the same draft.

## Settings [OFFLINE-VERIFIED]

The gift count includes outstanding choices and bonuses across visible packs. **All Chapters** is the initial scope. **Current Chapter** filters both the list and the bulk action. Keep the selection until the session ends. Clear queued presses and scroll to the top when switching scope. Bulk claims leave choices in the list. A filled item shows the fluid and volume per container in its tooltip and reward list. Long reward tables scroll with the wheel while their tooltip is open.

`<cache>/KnoxQuest/prefs.json` stores `themePreset`, `uiScale` (0.85, 1, 1.15 or 1.25), `sidebarPinned`, `collapsedGroups`, `showLabelsMode` (`hover` by default, `auto`, `always`), `edgeStyle` (`orthogonal`, `chevron`, `bezier`, `straight`), `reducedMotion`, `lang` (`AUTO` by default, or an installed code), `allowInMainMenu` (default `true`), `autoPinLimit` (default 5) and `pinnedHudPos` (normalized `x`, `y`). Pins, history, cameras and choices last for the session.

`canvasOpacity` defaults to 1 and accepts 0.65–1. `canvasPattern` accepts `none`, `grid` or `tile`. Choose `toast`, `chat` or `off` for `notificationStyle` and `full`, `titles_only` or `hidden` for `pinnedHudMode`. `pinnedHudScale` accepts 0.75–1.4. `pauseInSingleplayer` and `suppressAllAutoclaim` default to false. [ADR-012](DECISIONS.md) covers legacy settings.

## Canvas and HUD [OFFLINE-VERIFIED]

Drag or use WASD and arrows to pan. Wheel zoom anchors at the cursor. Home, Fit or a background double-click frames the chapter. Floating zoom controls sit at bottom right. At 100%, one world unit is 108 logical pixels. Below a 12 px radius, nodes become dots. Hover mode shows details in a tooltip. Auto shows two-line labels above 52% zoom and on focus. Every node centers its icon on both axes. Hover highlights prerequisites and immediate children in different colors. General tooltips wait 140 ms, offset 18 px on each axis and flip near screen edges. Reduced Motion stops chevron travel, easing and the 120 ms chapter fade.

Smart Pin adds available and unfinished quests in the current chapter up to `autoPinLimit` on request. Existing manual pins remain. To move the HUD, pin a quest, enable the HUD in Settings and select Drag pinned quests. Release to save or press Esc to cancel. With the book closed, the HUD and 3.6-second banners use the foreground draw list without creating interactive windows.

## Live acceptance [UNVERIFIED]

Retest first clicks, SP and MP cursor release and recapture, HUD click-through, FrameGen order and frame times on Arc B580 and GTX 1060. Native GL3 captures cover offline layout checks; live GPU verification remains pending.
