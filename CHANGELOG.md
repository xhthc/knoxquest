# Changelog

All notable changes to **KnoxQuest** are documented in this file.

## [1.0.4] - 2026-12-29

- [OFFLINE-VERIFIED] New profiles open in Tactile Dark with Fira Sans and curved links. Its `ftb_tactile` ID and Obsidian's `knox_native` ID preserve saved themes and edge choices. Settings also offers Field Manual and Tactical Slate.
- [OFFLINE-VERIFIED] The quest card displays fractional fluid readings, explains unavailable claims and opens the item inspector from the task row. If hiding the built-in guide leaves the book empty, use the button on the canvas to bring it back or the pencil to open the pack manager.
- [OFFLINE-VERIFIED] The sync, multiplayer request limits, pack imports and GLFW callback chain handle stale state and bound repeated work. Texture lookups and reward name pre-warming run on the game thread.
- [OFFLINE-VERIFIED] Long chapter group headings use the smaller bold face when needed. Both READMEs show the new default in six native 1920 × 1080 captures per language.
- [OFFLINE-VERIFIED] The first time you open the book, a single page shows your hotkey, how to claim rewards, where to look up items and how to invite teammates or edit quests. Press Esc or click **Open quest book** to dismiss it. Reopen it from Guide or Settings.
- [OFFLINE-VERIFIED] The right rail, hover highlights and controls share pixel centers. Item sprites fit inside all ten node shapes, and status icons leave the rims visible.
- [OFFLINE-VERIFIED] The editor gives longer labels more room. At 1366 × 768 and 125% scale, the Russian Publish button fits and the item picker keeps the right edge of each slot visible.
- [UNVERIFIED] Live play, including a dedicated server check for `LIVE-CRAFT-001`, is still pending.

### Release files [OFFLINE-VERIFIED]

| v1.0.4 file | Size | SHA-256 |
|---|---|---|
| `KnoxQuest_Client.jar` | `382,942 B` | `ee2fb4b4fff10097c1c0dca18366091b083022d4ecefe519c0c9cc3c78bdee50` |
| `KnoxQuest-client-v1.0.4.zip` | `2,007,314 B` | `fcb58911d26dd61575abc29a11894611b0d1a0adf4f6dd9c8875445fd5db82a7` |
| `KnoxQuest-server-lua-only-v1.0.4.zip` | `120,757 B` | `60f519064b0a32b06f98a278881f68a64c591d95652f2238ac2c7058bab59280` |
| `SHA256SUMS.txt` | `197 B` | `e2220cea57a2b032e802d550433db7878044373165839911962330d3e0a30f4f` |

## [1.0.3] - 2026-12-29

- [OFFLINE-VERIFIED] **Hide built-in field guide** removes the guide from your book, pack list and bulk claims. Settings stays available when the book is empty. The server keeps your progress and claims.
- [OFFLINE-VERIFIED] Item tips list each translated name once. Shortened task names keep the count of other accepted item IDs. Disabled quest buttons show a lock.
- [OFFLINE-VERIFIED] Loot tips name pawn shops, clock repair shops, small parcels and gifts. The main menu explains when loot data becomes available.
- [OFFLINE-VERIFIED] Both garbage bag types count toward the rain collector supplies. The guide explains how to unpack bags, turn in water and find tires. English and Russian task labels now match the items and actions more closely.
- [UNVERIFIED] A dedicated server log confirming the fix for `LIVE-CRAFT-001` is still pending.

## [1.0.2] - 2026-12-28

- [LIVE-VERIFIED] A dedicated server reported a Lua error when the crafting tracker called `getCraftCount` on a Java history entry.
- [OFFLINE-VERIFIED] The tracker now checks the result of the recipe itself. A successful craft counts once and can match secondary products. Building checks placement. Generic farming tasks count verified compost deposits, and driver arrival checks the vehicle and game hours.
- [OFFLINE-VERIFIED] Collect rewards from the current chapter or all visible chapters. Both actions leave choices for you. Filled containers show the fluid and volume. The four themes have separate icon backgrounds. Long prerequisites and follow-up titles can use two lines.
- [OFFLINE-VERIFIED] The editor offers ZIP export for large clipboard codes and a new ID when an installed mod owns the import ID. Paste keeps the selected chapter, avoids overlapping nodes and preserves task order. Properties explains manual ID entry when catalogs are empty and flags Cyrillic text in English fields.
- [OFFLINE-VERIFIED] The book applies saved settings before drawing, restores input after window replacement and refreshes label caches on a language change or Ctrl+R. Pins and camera positions reset between sessions.
- [UNVERIFIED] Update clients and server together. Retest crafting and chapter claims in a dedicated world with the active mods before rollout.

## [1.0.1] - 2026-12-28

- [OFFLINE-VERIFIED] Empty a reward container and unequip it before opening it. A refused attempt keeps the crate and its contents. Hand-ins skip equipped items. The receipt includes generators placed on the ground. Generators cannot serve as physical reward crates.
- [OFFLINE-VERIFIED] Trackers recognize barricades built from the context menu, water applied during the action, petting and meat removed from a hook. Split bottles can meet a litre target. Smoking no longer counts as a generic meal. Bulk loot and compost transfers use per-item checks, and moving personal items between bags gives no loot credit.
- [OFFLINE-VERIFIED] The client orders team updates, ignores repeats and blocks claims when a required user pack is missing. Admins can reopen unpublished drafts by ID. If an update fails, export the draft, retry or exit. A reverted menu save reports the failure.
- [OFFLINE-VERIFIED] The inspector pairs ingredients with their products, shows attached fluids and individual quantities, and excludes conditional wildcards from unrelated uses. Hover shows loot alongside crafting. Location labels cover more rooms and vehicle compartments. Generator floor placement has a separate note. Missing tables and lookup failures can retry.
- [OFFLINE-VERIFIED] All-optional lists explain how many tasks to finish. Animal actions have separate labels. Solo chat notifications use banners. Closing the book consumes held Escape; scrolling cancels queued emergency claims. Pack text uses a supported separator for right arrows.
- [OFFLINE-VERIFIED] Both READMEs have six native 1920 × 1080 screenshots. CI uses Node 24 actions.
- [UNVERIFIED] Update the client and server together for live acceptance. Test the actual mod list and a dedicated world with two players before rollout.

## [1.0.0] - 2026-12-27

- [OFFLINE-VERIFIED] The pencil works in the main menu. Create a user pack or save a local copy. SP and dedicated servers read indexed user packs through Lua.
- [OFFLINE-VERIFIED] Export a pack or companion mod as a ZIP. Import either through Settings or the editor. Copy a chapter or quest with its translations and paste it in one undoable step.
- [OFFLINE-VERIFIED] The book uses vector controls, camera and sidebar springs, completion outlines, reward feedback and a toast countdown. Reduce motion skips these transitions.
- [OFFLINE-VERIFIED] The companion template has seven vanilla quests in two chapters. `new_pack.py` gives them unique IDs. `package_release.ps1` produces separate client and server archives and their SHA-256 checksums.

- [OFFLINE-VERIFIED] Item sprites sit in the center of their slots. Only stacks larger than one show a count. Item tips follow the cursor. Hold Shift to see item IDs and loot table keys. Edit Mode and diagnostics also show them.
- [OFFLINE-VERIFIED] The loot list distinguishes kitchen supplies and makes smaller weights easier to compare. Chapter numbers use the font's natural spacing. English and Russian instructions now name the actions and supplies involved.
- [OFFLINE-VERIFIED] New profiles follow the game language. Settings offers manual overrides and a checkbox for main menu preview. Both defaults preserve access to the book without a world.
- [OFFLINE-VERIFIED] Add a language in Properties and edit one translation at a time with the English source below it. Community packs can ship a single dictionary. The guide and interface still require matching English and Russian keys.
- [UNVERIFIED] Test in game before updating clients and servers together.

## Phase 5.5 / 2026-12-27

- [OFFLINE-VERIFIED] Task rows show item names and alternatives, targeted recipes, skills and fluid amounts. Authors can edit titles and multiline hints for tasks, bonuses, rewards and table entries in both languages.
- [OFFLINE-VERIFIED] Hover an item to preview ingredients or loot locations. Click or press R to inspect it. Press U for uses. Right-click a choice to inspect it without selecting it. The guide includes hints for a can opener, tweezers and a jack.
- [OFFLINE-VERIFIED] MP drafts use compact JSON and accept up to 1,048,576 UTF-16 units. Files on disk keep their indentation. A scroll or teammate update that moves a reward no longer turns an inspection click into a claim.
- [UNVERIFIED] Coordinated rollout and live co-op testing are pending.

## Phase 5.3 / 2026-12-27

- [OFFLINE-VERIFIED] Team leaders can invite online players by clicking a name. Manual entry and safehouse invitations remain available. Players see new invitations, shared completions and optional tasks while the book is closed.
- [OFFLINE-VERIFIED] Choose F9, K, J, F8 or Home in Settings. F9 remains the default. The guide and Close tooltip show the current key. Chat and text fields keep keyboard input.
- [OFFLINE-VERIFIED] Pack authors can hide replaced packs by default. Turn on **Show replaced packs** in Settings to restore them. Bulk collection skips hidden packs.
- [OFFLINE-VERIFIED] Resetting solo progress keeps earned stages, titles and crate records. The book remembers reserved rewards after a reset. Teams discards queued clicks when a roster update moves the buttons.
- [OFFLINE-VERIFIED] The validator checks file name case in the engine and staged companion mods. The dedicated-server simulation covers reconnects, respawns and competing reward claims on the B42 Kahlua VM.
- [UNVERIFIED] Live Linux hosting, two physical clients, inventory replication and camera recapture still need an in-game test.

## Phase 5.2 / 2026-12-27

- [OFFLINE-VERIFIED] The vanilla guide gives rolled items on claim. Six former crate payouts use the same tables and reward IDs. The receipt shows the delivered items and counts in the player's language.
- [OFFLINE-VERIFIED] Reward Crates have English and Russian item names. Open them from the inventory, a bag, or a reachable floor or world container using the top context-menu option. Issued crates with a matching saved origin remain redeemable.
- [OFFLINE-VERIFIED] Fixed the B42 ImGui context wrapper alias that could select KnoxQuest's fonts in Viewpoint Settings. Native GL tests cover both initialization orders.
- [UNVERIFIED] Retest Viewpoint Settings and reward delivery in a live SP save and on a dedicated server.

## Phase 5.1 / 2026-12-27

- [OFFLINE-VERIFIED] Fixed the ZombieBuddy 2.3.4 registration error that prevented quest sync and hid the editor pencil. The smoke test now checks the Lua global and its methods after registration.
- [OFFLINE-VERIFIED] The quest window explains why quests are read-only in single-player and multiplayer. A missing bridge produces one warning at game start.
- [OFFLINE-VERIFIED] Shortened chapter and group names, restored natural digit widths in headings and widened the opaque background behind node labels.
- [UNVERIFIED] Confirm the first checkmark, reward and editor access in a live world.

## Phase 5 / 2026-12-27

- [OFFLINE-VERIFIED] Open the pencil to edit a pack, select and move nodes, import inventory, edit translations and inspect tasks and rewards. Undo and redo retain 100 changes. SP saves sorted JSON with per-file backups.
- [OFFLINE-VERIFIED] Admins can grant Questmaster access. MP drafts stay separate from the live world until publication. See [the editor guide](docs/PACK_FORMAT.md).
- [OFFLINE-VERIFIED] The vanilla survival guide replaces the demo. Six groups contain 12 chapters, 97 quests and eight town visits. The old pack now lives under `tests/`. Its quest IDs do not transfer progress to the guide.
- [UNVERIFIED] Test new and existing saves, server restarts, two-client publication and reward claims in game.

## Phase 4.6 / 2026-12-27

- [OFFLINE-VERIFIED] The quest map now fills the screen between two rails. Choose labels, patterns, opacity, moving chevrons, HUD size, notifications and SP pause in Settings. Ctrl+F accepts IDs and `#tag`.
- [OFFLINE-VERIFIED] Open the gift to collect one reward, choose an item or claim all non-choice rewards. The new example shows a large hub, floating labels, ordered tasks and two mutually exclusive routes.
- [OFFLINE-VERIFIED] The server checks task order, branch limits and team joins. Optional completions no longer trigger another chapter banner. See [ADR-012](docs/DECISIONS.md).
- [UNVERIFIED] Test SP and dedicated multiplayer before rollout.

## Phase 4.5 / 2026-12-27

- [OFFLINE-VERIFIED] The book opened in Knox Native by default. Settings offered the preset now called Tactile Dark, Field Manual and Tactical Slate. [ADR-011](docs/DECISIONS.md) explains how existing preferences migrate.
- [OFFLINE-VERIFIED] Added condensed headings, two body weights, fixed-width digits and a missing-font warning. See the [font and license list](mod/42/media/fonts/README.md).
- [OFFLINE-VERIFIED] Added a status legend and keyboard hints. Quest windows show prerequisites and follow-up quests side by side. Selected rewards use a check and a square outline. Teams, timers, search, the guide and the pinned HUD use the same type and spacing.
- [UNVERIFIED] In-game SP and dedicated multiplayer acceptance are pending.

## Phase 4 / 2026-12-27

- [OFFLINE-VERIFIED] Added Teams to the book. Create a team, invite players by name or safehouse, choose a color and select a personal title. The server shares task progress and stages. Personal rewards pay each player once. A shared reward goes to the first claimant.
- [OFFLINE-VERIFIED] Added server timers for repeatable quests and replacement items. The book displays the remaining time. [Pack format](docs/PACK_FORMAT.md) explains reset timing and which progress stays with a team when someone leaves.
- [OFFLINE-VERIFIED] Added mixed item counts, building keywords, driver destinations, game-hour windows, crawler kills and farming checks. The Kahlua suite covers invalid intents, team changes, partial grants, missing save fields and clock rollback.
- [OFFLINE-VERIFIED] Added a standalone test renderer for four visual studies. The client keeps its existing theme and font.
- [UNVERIFIED] Test SP and dedicated MP with two clients before rollout. A game crash can interrupt inventory and world saves independently. Review any reserved payouts manually.

## Phase 3 / 2026-12-27

- [OFFLINE-VERIFIED] Added pure Lua progression and rewards in SP and MP. The server tracks each username, checks submissions and choices, reserves claims before payouts and validates physical loot crates. The client switches from read-only preview after a server handshake. Dedicated servers no longer require ZombieBuddy.
- [OFFLINE-VERIFIED] `ITEM` rewards can specify `fluid` and `fluidAmount` to fill each new container before delivery.
- [OFFLINE-VERIFIED] Added trackers for the 20 task types, explicit inventory checks and two-second travel sampling. Client and server discover companion packs. Pack-local EN/RU dictionaries can reuse keys across packs. See `docs/PACK_FORMAT.md` for the index, field names and installation rules.
- [OFFLINE-VERIFIED] Added map navigation, measured tooltip widths, a subdued HUD toggle and a missing-server notice. Removed empty dependency tabs. The vanilla workshop now uses `SawLogs`, `MakeWoodenBoxTrap` and `Wood_Crate_Lvl1`.
- [UNVERIFIED] SP and dedicated MP playtests are pending. Scheduled resets, team distribution and overhead title rendering remain off. A failed engine mutation can leave a reserved claim requiring manual review.

## Phase 2.6 / 2026-12-26

- [OFFLINE-VERIFIED] Replaced the right drawer with a centered quest window, separate task and reward columns, choice slots, clickable descriptions and lists of prerequisites and dependants. Added a sliding chapter rail, navigation history, a search palette, filters, Settings and a one-page Guide.
- [OFFLINE-VERIFIED] Queued short mouse presses, processed chapter selection before drawing the graph and blocked keyboard panning during text entry. Adjusted node labels, hover delay, shape outlines and connection endpoints. Smart Pin runs on demand.
- [OFFLINE-VERIFIED] Added `ftb_classic` (default), `knox_atlas`, `blueprint`, UI scaling and cache preferences with legacy HUD position support. Extended the vanilla example and schemas with optional task bonuses, gated zones, repeat metadata and a replacement item preview.
- [UNVERIFIED] Phase 3 will add gameplay trackers and external mod discovery. Server grants, timers and persistent progress remain outside the preview.

## Phase 2 / 2026-12-26

- [OFFLINE-VERIFIED] Moved the vanilla sample to `media/data/packs/example_pack/`. Added manifests, active mod requirements, optional objectives, weighted reward tables, cross-chapter references, automatic DAG placement and a local progress preview. See `docs/PACK_FORMAT.md` for breaking JSON changes.
- [OFFLINE-VERIFIED] Added the fullscreen Knox Field Atlas, ten node shapes, tinted zones, dependency highlighting, fuzzy search, filters, chapter cameras, task cards, choice slots and Claim All. The bilingual example contains 22 quests in five chapters.
- [OFFLINE-VERIFIED] Added a click-through pinned HUD, external HUD preferences, completion banners and a guarded Viewpoint MP cursor signal. Native ImGui draw data and four ZombieBuddy patch descriptors were checked offline.
- [UNVERIFIED] Live cursor behavior, GPU frame time and game textures require in-game checks. Gameplay trackers and server payouts are outside this preview.

## [0.1.0-alpha] - 2026-12-25

### Phase 0.5 — Repository Finalization & Multi-Agent Parity
- Renamed repository, Mod ID, Java package (`io.github.xhthc.knoxquest`), client JAR (`mod/42/media/java/client/KnoxQuest_Client.jar`), and repo slug (`xhthc/knoxquest`) cleanly to **KnoxQuest**.
- Finalized `ADR-004` (`MIT` license, primary Cyrillic OFL-1.1 UI font `Inter` with `Noto Sans` optional note, explicit non-affiliation attribution).
- Added evidence tags (`[LIVE-VERIFIED]`, `[TESTER-CLAIM]`, `[OFFLINE-VERIFIED]`, `[UNVERIFIED]`) for technical notes.

### Phase 1 — Buildable ImGui Vertical Slice & Offline ZombieBuddy 2.3.4 Weaving `[OFFLINE-VERIFIED]`
- Added deterministic `scripts/build_java.ps1` (synced with `java/build.gradle` and GitHub Actions CI pure-Java core test step).
- Implemented zero-dependency pure-Java core (`MiniJson`, `QuestModel`, `PackLoader`, `GraphCamera`, `SnapshotStore`) loading `theme.json`, `example_pack`, and EN/RU `IG_UI.json` strictly from disk outside the JAR, with `AtomicReference<RenderSnapshot>` hot-reload (`Ctrl+R`) and inline error reporting.
- Implemented fail-closed ZombieBuddy `@Patch` layer (`Patch_DisplayUpdate` with per-frame depth guard, `Patch_MouseUpdate`, `Patch_KeyboardState`) and `@Exposer.LuaClass` `KnoxQuestBridge` in exact `javaPkgName` per verified ZB 2.3.4 discovery rules.
- Implemented isolated Dear ImGui host (`KnoxQuestOverlay` with `ImGuiImplGl3("#version 130")`, `Core.isImGui()` guard, context/FBO save-restore, chained GLFW char/scroll callbacks, Cyrillic TTF loader with ASCII fallback notice, circuit breaker, `F9`/`Esc`/`Ctrl+R`/`Ctrl+Shift+D`, 4-node DAG canvas with pan/zoom-to-cursor `0.3x..3.0x`, frustum culling, vector shapes, cached `Texture.getID()` icons, and local state transition drawer).
- Added minimal 7-bit ASCII Kahlua-safe `mod/42/media/lua/client/KnoxQuest_Bridge.lua` popup anchor for non-invasive Viewpoint `0.1.7.2` FPS cursor unlock/relock.
- Verified with `CoreUnitTests` (`5/5` assertion groups) and real offline `PatchEngine.applyPatches("io.github.xhthc.knoxquest", cl)` (`3/3` targets transformed, `0` errors). Live in-game GPU/Viewpoint verification pending (`[UNVERIFIED]`).
