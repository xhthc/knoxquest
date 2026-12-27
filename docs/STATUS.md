# KnoxQuest Project Status

**Current Phase:** Phase 5.2 loot delivery and ImGui isolation [OFFLINE-VERIFIED].
**Next Milestone:** SP acceptance, then a dedicated MP test with two clients [UNVERIFIED].

> **Evidence Tags:** `[LIVE-VERIFIED]` (in-game PZ 42.23.0 + logs), `[TESTER-CLAIM]` (tester report awaiting log repro), `[OFFLINE-VERIFIED]` (`javap`/unit tests/offline `PatchEngine.applyPatches`), `[UNVERIFIED]` (untested runtime behavior).

---

## Active Baton

- [OFFLINE-VERIFIED] Phase 5.2 starts at `6365399`. The guide uses the same weighted tables and reward IDs for six immediate `RANDOM` payouts. Both locales have 536 guide keys and 389 UI keys. Item-name JSON resolves in B42 in both locales. Native captures at 1366×768 show localized receipts over an open quest window and with the book closed on Intel Arc B580.
- [OFFLINE-VERIFIED] B42's mutable `ImGuiContext` wrapper overwrote KnoxQuest's saved pointer and Viewpoint's retained handle. Both init orders fail with Phase 5.1 and pass with the private KnoxQuest handle and pointer restoration. Tests check distinct contexts, atlases, default fonts and GL textures with default and installed fonts. See [ADR-005 audit](API_CONTRACT_ZB_B4223.md#35-adr-005-phase-52-context-and-font-isolation-offline-verified).
- [OFFLINE-VERIFIED] Kahlua covers direct grants, recipient-only summaries, replay, worn bags, the floor, adjacent containers, reach, safehouse checks and redemption of a saved Phase 5.1 crate. Two Java 21 builds produced the same SHA-256. All 62 core groups, the four exact ASM targets, the real Exposer, eight Python tests and repository validation passed. The 68-class client JAR has zero JSON. All six reward tables match Phase 5.1 byte for byte. Vanilla verification checks 64 localized reward item names in each locale and eight town centers.
- [UNVERIFIED] Retest Viewpoint Settings in both opening orders and collect items and crates in existing SP and dedicated MP saves. Check local menu organizers and MP inventory replication.

## Phase 5.1 history

- [LIVE-VERIFIED] Phase 5 on PC #1 ran in single-player on 42.23.0. ZombieBuddy 2.3.4 logged `Exposing class to Lua: KnoxQuestBridge as KnoxQuestBridge`. The save contained tracked progress but lacked the preference written by `request_sync`.
- [OFFLINE-VERIFIED] Phase 5.1 starts at `22e61f4`. The real `Exposer.afterExposeAll()` regression test rejected the Phase 5 JAR and retained the global and three callable methods with the empty alias. See [ADR-006](DECISIONS.md). Kahlua tested one warning on a missing bridge, recovery, SP sync and editor access.
- [OFFLINE-VERIFIED] Two Java 21 builds matched byte for byte. All 61 core groups, four ASM targets, eight Python tests, pack validation and vanilla resource checks passed. `Display.update()V` stays untouched. EN and RU each have 388 UI keys and 536 pack keys. All 11 Lua files and the harness are ASCII with no bare `next` or `OnPlayerUpdate`.
- [OFFLINE-VERIFIED] Native Arc B580 captures in `build/phase51/1920x1080/` use the packaged JAR, installed fonts and simulated replies. SP and MP banner pixels matched with the quest window open and closed in both languages. All 12 titles fit with room for a gift. PT Sans Narrow heading digits went from 14 to 10 px. The four labels on the two vertical links matched frames without edges, including an 8 px vertical margin, in `auto` and `always`. The synced checkmark queued `submit_task:v_first_page:step_1` and the pencil opened the editor.
- [OFFLINE-VERIFIED] Installed `2213c19` on PC #1. All five process checks found the game stopped. The previous JAR and approved entry matched Phase 5. `Zomboid/backups/knoxquest-phase51-20261227-041840/` contains all 61 original files and approvals. Only `mods[256].jar_hash` changed in approvals. All 46 release files match the source, and the 15 fonts and licenses and client preferences retained their original bytes. Installed validation, the real Exposer and four ASM checks passed. Core and Kahlua tests passed on a copy of the installed data. All 16 native captures matched the pre-install PNGs byte for byte.
- [UNVERIFIED] Retest sync in an existing SP save, submit the first checkmark, claim once, open the editor and reload the save. Then test a dedicated server with two clients and a server without KnoxQuest.

## Phase 5 history

- [OFFLINE-VERIFIED] Phase 5 starts at `7b0a2cc`. `d9637fd` adds the isolated editor model, history, validation and file writer. `b32c807` ships `vanilla_b42` and moves the demo into `tests/packs/example_pack`. See [ADR-013](DECISIONS.md) and [the authoring guide](PACK_FORMAT.md).
- [OFFLINE-VERIFIED] `bf421bc` adds the visual editor and server publication protocol. Independent read-only review approved the guarded PC #1 install after the fixes, including accepted and unacknowledged SP saves at disconnect. The main session ran the commands. Two `--release 21` builds matched byte for byte: SHA-256 `ffd871e37d4b578e504453026106be29abe7472d4cff3934d5ccd17248997be0`. All 61 Java groups, Kahlua, eight Python tests and four exact ASM targets passed. `Display.update()V` stays untouched. The 11 mod Lua files and test harness are ASCII with no bare `next` or `OnPlayerUpdate`. JDK 25 warns about Byte Buddy's `Unsafe` calls and the Windows-only file lock test's `ExtendedOpenOption`.
- [OFFLINE-VERIFIED] The guide has 97 quests (29 optional), 122 tasks, 137 direct rewards and 10 bonuses. Six groups contain 12 chapters with 24 zones, 23 labels and 11 links. Six reward tables and all 20 task and 11 reward types load. Three optional hand-ins consume resources. Both languages have 536 pack keys and 387 UI keys apiece.
- [OFFLINE-VERIFIED] `scripts/verify_vanilla.py` matches 131 item/icon IDs, 17 perks, 15 entities, 13 recipes, two fluids, two animal types, one trait and eight visit/reveal centers to local 42.23.0 sources. This checks references. It does not establish that every objective can be completed in play.
- [OFFLINE-VERIFIED] Java tests check undo during a save, stale and incomplete publications, a locked Windows file, rollback on Lua rejection and a client read failure after Lua acceptance. Kahlua tests simulate players, teams, missing editor metadata, stale claims, role changes, interleaved packets, a 524,288-unit draft, expiry across publication and crate ownership. Legacy crates without a pack and mod stay in the inventory and cannot be redeemed.
- [OFFLINE-VERIFIED] `build/phase5/{1366x768,1920x1080}/` holds 22 OpenGL framebuffer captures per size on Intel Arc B580. The fixture checks the editor classes came from the packaged JAR. It uses installed fonts, 504 mappings to vanilla textures in memory, simulated input and server replies. Coverage includes the Russian picker, Here, import and undo, rejecting a cycle, removing an edge, an outstanding save during undo, a stale acknowledgement, revocation and session changes.
- [OFFLINE-VERIFIED] Installed `1543c16` on PC #1. All five process checks in the deployment script found the game stopped. The installed JAR and approved entry both matched the Phase 4.6 review hash before replacement. `Zomboid/backups/knoxquest-phase5-20261227-032744/` contains the 47 previous files and approvals. Only `mods[256].jar_hash` changed. Preferences, eight fonts, five licenses, legacy Inter and OFL match their prior bytes. The 46 release files match the source, with `vanilla_b42` as the sole active pack. Installed validation, 61 core groups, Kahlua on a copy and both native capture runs against the installed JAR passed.
- [UNVERIFIED] In disposable SP, test edits while paused, local pack reload, cancellation, inventory, grants, the clipboard, save/restart and cursor recapture. On a dedicated server, use two clients to check access changes, private draft recovery, concurrent publication, stale submissions, simultaneous claims, team transitions and persistence. Check Viewpoint, FrameGen and timings on both GPUs.

## Phase 4.6 history

- [OFFLINE-VERIFIED] Phase 4.6 starts at `ef7df0c`. `50e781a` adds the full-height layout, grouped collection, pack fields and schema checks. [ADR-012](DECISIONS.md) covers settings migration, branch limits, order, pause and legacy saves. [Architecture](ARCHITECTURE.md) documents both loaders, the scalar queues and Lua authority.
- [OFFLINE-VERIFIED] `ba4bd06` implements the progression rules. The follow-up drops queued clicks after the reward list moves, accounts for intersecting pattern lines in contrast checks and drains intents during an SP pause owned by the book. Two Java 21 builds produced SHA-256 `5b2f1cc1c1ffe0a195275496707aa9cf37e661ec1476fef9e23574e91b55d244`. The 44 core test groups cover visibility, reload, claim intents, ordered steps, branch limits and chapter notifications, including a profile snapshot after automatic title delivery. Installed Kahlua with simulated objects covers task order, stale indexes, consumed items, conflicting and legacy joins, expiry, shared stages, suppression before sync, pause and MP speed isolation. Bypassing the join check in a temporary copy failed both conflict tests. Python: seven tests. EN/RU: 267 keys each. Nine Lua sources and the test script: ASCII, zero bare `next` calls or `OnPlayerUpdate` references. Four exact ASM targets passed. `Display.update()V` stays untouched. Byte Buddy reports an `Unsafe` deprecation on JDK 25.
- [OFFLINE-VERIFIED] Native Arc B580 framebuffer captures in `build/phase46/{1366x768,1920x1080}/` use installed fonts, 37 vanilla item mappings in memory, simulated input, world backdrops and server replies. Stress fixtures cover 34 chapters and a 625-node graph with 1,200 edges. The floating heading over black and white at 65% canvas opacity measured 13.09:1 in Knox Native, 11.60:1 in FTB Tactile, 5.24:1 in Field Manual and 10.94:1 in Tactical Slate.
- [OFFLINE-VERIFIED] Independent read-only review approved the final build after all 11 findings were addressed. The native fixture rejected two queued clicks after the first payout disappeared and accepted a fresh click on the new row. The minimum calculated edge contrast across all four presets, both background extremes and pattern intersections was 3.104:1.
- [OFFLINE-VERIFIED] Installed `d6294a0` on PC #1. All five process gates returned zero. `Zomboid/backups/knoxquest-phase46-20261227-022543/` contains the previous 47 files and approvals. The installed JAR and approved entry both matched Phase 4.5 before replacement. Only `mods[256].jar_hash` changed. All 32 release files match the source, and the eight TTFs, five licenses, legacy Inter and OFL match the backup. Preferences stayed byte-identical, including the saved `auto` label mode. Installed example validation, 44 core groups, Kahlua on a copy and 37 native captures per resolution passed. No companion pack was deployed.
- [UNVERIFIED] Test SP pause, pending commands, chat, input, cursor recapture and live inventory overflow. Then test a dedicated server and two clients, concurrent claims, joins, save/reload, Viewpoint/FrameGen order, Arc B580 and GTX 1060 frame times. No private content belongs in the engine or installation.

## Phase 4.5 history

- [OFFLINE-VERIFIED] Phase 4.5 starts at `69dcd7f`. [ADR-011](DECISIONS.md) replaces the single-weight font choice. [The design system](DESIGN_SYSTEM.md) describes the four presets, keyboard controls, settings, task slots, side lists, timers and HUD. The former default pair migrates to `knox_native` and `orthogonal` in memory. All JSON stays external.
- [OFFLINE-VERIFIED] Two Java 21 builds were byte-identical: 145,278 bytes, 58 classes and the manifest, zero JSON, SHA-256 `455a079542d90b53a206b6913b5c1659fb32eb028d461c1e7ae139e7df8c3d8d`. All 33 core groups, real Kahlua with simulated game objects, five Python tests and the four exact ASM targets passed. `Display.update()V` stays untouched. JDK 25 reports a Byte Buddy `sun.misc.Unsafe` deprecation. Inverting the legacy edge migration in a temporary copy failed the preference test. EN/RU: 243 keys each. Nine Lua sources and the test script passed ASCII, bare `next` and `OnPlayerUpdate` checks.
- [OFFLINE-VERIFIED] `build/phase45/{1366x768,1920x1080}/` holds 21 native GL captures per size on Intel Arc B580. The fixture runs the JAR's `FieldAtlas` with simulated input and server replies, plus 37 item mappings to vanilla textures read in memory. It checks presets, link geometry, choice and bonus intents, side navigation, timers, search, 34 chapters, 625 nodes and 1,200 edges, and closed HUD capture flags. A long-title fixture uses a four-digit count. The filtered and hovered 1366x768 samples measured 8.96:1 for locked text and 4.59:1 for a connecting edge.
- [OFFLINE-VERIFIED] All eight TTFs and five OFL texts matched the local Design Lab source manifest. Native checks cover Cyrillic, punctuation, fixed digit advances, missing headings, identical body files, malformed TTF data, legacy Inter and the ASCII warning. These captures do not use the game process.
- [OFFLINE-VERIFIED] Independent read-only review approved the fixes for contrast, node hit areas, pack emphasis, state glyphs and claim wording. The reviewer used the sources, images and logs. The main session checked the Git diff, excluded artifacts and ran the builds.
- [OFFLINE-VERIFIED] Installed `8e6c87d` on PC #1. Six process checks found no running game. `Zomboid/backups/knoxquest-phase45-20261227-014648/` holds the previous 34 mod files and approvals. Both the installed JAR and approved entry matched the Phase 4 hash before replacement. Only `mods[256].jar_hash` changed. Preferences stayed byte-identical. Verified all 47 installed files: 32 release files, eight TTFs and five licenses, plus legacy Inter and its license. Installed pack validation, all 33 core groups, Kahlua on a copy and both native capture runs against the installed JAR and fonts passed. No companion pack was deployed.
- [UNVERIFIED] Test SP first, then a dedicated server and two clients. Check cursor release, callbacks after window recreation, HUD click-through, item atlas UVs, grants and persistence, Viewpoint and FrameGen order, Arc B580 and GTX 1060 frame times. Do not enable companion content without reviewing its reward replacements and unsupported objectives.

## Phase 4 history

- [OFFLINE-VERIFIED] Phase 4 builds on `a79f05b`. [ADR-010](DECISIONS.md#adr-010-team-membership-claims-and-cooldowns-offline-verified) records membership, claim ownership, reset intervals and split rules. See the [B42.23.0 audit](API_CONTRACT_ZB_B4223.md#7-phase-4-membership-and-clock-audit-offline-verified) and [pack format](PACK_FORMAT.md#phase-4-distribution-and-timers-offline-verified).
- [OFFLINE-VERIFIED] Two Java 21 builds produced the same 140,747-byte JAR, SHA-256 `101bc97088daa642e5ec7ba702ac617f65e220ce3af60421d803939eb811395c`. It contains 56 classes and the manifest, zero JSON and no study classes. All 31 core groups and four exact ASM targets passed. `Display.update()V` stays untouched. Byte Buddy still emits a `sun.misc.Unsafe` deprecation warning on JDK 25.
- [OFFLINE-VERIFIED] Real Kahlua with simulated game objects covers team changes, independent and shared payouts, failed grants after delivery, title selection, safehouse invites, daily and weekly deadlines, replacement items, incomplete saves, clock rollback and tracker filters. Removing the emergency cooldown check in a temporary copy failed the replay test. Nine engine Lua files and the harness passed ASCII, bare `next` and `OnPlayerUpdate` checks. EN/RU: 234 keys each. Five Python tests passed. The validator reported zero errors. OpenCode 2.6.7 loaded the three scoped profiles and the read-only reviewer.
- [OFFLINE-VERIFIED] Native Arc B580 captures in `build/phase4/` exercised the Phase 4 book at 1366x768 with test icons, Inter, injected presses and mock replies. Checked preview gating, Cyrillic input, team controls, titles, emergency claims and timers. Separate `build/design_lab/` studies rendered eight 1920x1080 views with 25 vanilla icons and two 3840x2160 comparison sheets.
- [OFFLINE-VERIFIED] Independent read-only review approved the fixes for split progress, claim history, passive repeats and direct dependencies. Installed `c6d0c18` on PC #1. Three deployment process checks and a post-install check found no running game. `Zomboid/backups/knoxquest-phase4-20261227-010058/` contains all 33 previous files and approvals. The installed JAR and approved entry both matched the Phase 3.3 SHA before replacement. Only `mods[256].jar_hash` changed. All 32 release files match; Inter and OFL match the backup. The installed example passed validation, all 31 core groups passed against the installation and the Kahlua suite passed on a copy of it. No content mod was enabled.
- [UNVERIFIED] Use a disposable SP world, then a dedicated server and two clients. Test save/reload, simultaneous claims, changes of team, SafeHouse, clock changes, replacement item overflow, compost transfers, UI focus and other mods. Do not enable additional packs until their item providers and restricted objectives have been checked. A grant interrupted by an engine exception can require manual recovery.

## Phase 3 history

- [OFFLINE-VERIFIED] Phase 3.1 `d5d4122` records the [B42.23.0 audit](API_CONTRACT_ZB_B4223.md#6-phase-3-server-and-transport-audit-offline-verified). Phase 3.2 `838d6a2` adds Lua authority, per-username claims, physical crates, a Kahlua harness and a session-scoped bridge. Phase 3.3 adds trackers, active mod discovery, local translations, native player field sync and book controls.
- [OFFLINE-VERIFIED] Two Java 21 builds were byte-identical: 134,146 bytes, SHA-256 `0d0e4f3e4f66b53245269bc66a73f0147e0f41213e7b04ca1d314589f5a00632`, 55 classes, zero JSON. All 28 core groups and 4 exact ASM targets passed. `Display.update()V` stays untouched. The bundled Byte Buddy emitted a JDK 25 `sun.misc.Unsafe` deprecation warning.
- [OFFLINE-VERIFIED] Build runs `scripts/test_server.lua` through the installed Kahlua VM with mock game objects. Checks cover all 20 task types, 11 reward types, admin rejection, item and fluid preflight, double claims, partial grant failure, forged crates, replacement characters and companion pack lookup. Removing the duplicate claim guard in a temporary copy caused the replay test to fail. A separate generated 624-quest fixture loaded, including a 602-node chain.
- [OFFLINE-VERIFIED] `validate_all.py --update-map` returned zero errors. Five Python tests passed. Eight engine Lua files: zero non-ASCII bytes, bare `next` calls or `OnPlayerUpdate` references. EN and RU each have 214 UI keys. Native Arc B580 ImGui captures in `build/phase3/{nails,preview,visit}.png` used test icons and Inter at 1366x768. Checked the missing-server banner, disabled submit, pin, short tooltip, empty wing hit area and map intent.
- [OFFLINE-VERIFIED] PC #1: three stop checks returned zero. `Zomboid/backups/knoxquest-phase3-20261227-002013/` contains the 24 previous files and approvals. All 31 release files match the installed copy. Inter and OFL match the backup. The owner confirmed the installed Phase 2.6.2 hash as the replacement condition. Only `mods[256].jar_hash` changed; all other bytes match. Installed pack validation, core and Kahlua tests passed.
- [OFFLINE-VERIFIED] The filled-container grant passed a randomized-content replacement test and rejected an overfill. Two more stop checks returned zero. `Zomboid/backups/knoxquest-phase3-20261227-002431/` captures the installed Phase 3 files before this Lua-only update. The client JAR and approvals stayed byte-identical.
- [UNVERIFIED] First use a disposable SP world. Check the workbench auto-grant, fluid, consumption, crate opening, recipe history, fishing and skill/kill credit. Save, reload and replace the character. Then test a dedicated Lua-only server, concurrent clicks, disconnect/reconnect, role gates, map discovery, overflow and companion packs. Check preview on a server without the mod. No game session or remote deployment took place. Engine exceptions can leave partial side effects and reserved keys. Team rewards and automatic repeat resets remain disabled.

## Earlier client evidence

- [LIVE-VERIFIED] PC #1 recording, Phase 2.3: F9 filled the screen over the hotbar, inventory and minimap. Inter Regular rendered crisp Cyrillic. Vanilla item atlas UVs, chain highlighting and chapter changes rendered.
- [TESTER-CLAIM] Intermittent missed first clicks and stale quest details on the recorded build. The recording does not identify event timing.
- [OFFLINE-VERIFIED] Baseline native ImGui reproduction: `graph()` drew `getting_started` and `ex_tools` in the press frame that selected `first_aid`. Phase 2.6.1 consumes the press before the graph. A press with no held button switched the camera and cleared selection in that frame at both test sizes. Back and forward restored the expected pages.
- [OFFLINE-VERIFIED] Phase 2.6.2: 125,469 bytes, SHA-256 `2ab0365419e39be4d4a1d3747d242260b6e54d2a54909cdb0abbb9292c14c561`. Java 21, 24 core groups, 4 exact weave targets, 0 JSON entries. All 37 item types matched local vanilla scripts. EN and RU each have 209 keys. The preview has 3 groups, 5 chapters, 22 quests, 10 zones, 3 cross-chapter references and one emergency item.
- [OFFLINE-VERIFIED] An injected press and release between ImGui frames left the polled button up. The new queue retained one press. Five simulated callback events reached the previous listener, including one with the book closed. Native checks covered search, link and dependency navigation, choice and bonus claims, Esc, Smart Pin, HUD edit cancel and closed capture flags.
- [OFFLINE-VERIFIED] Local GL3 framebuffer captures: `build/phase26/{1366x768,1920x1080}/` (11 views each), plus `1280x720/` RU scale checks. Used the installed Inter Regular font and original test textures. Fit drew all 625 nodes of a 1,200-edge fixture. A separate 34-chapter fixture exercised scrolling and filtering. The renderer reported Intel Arc B580; these tests did not run the game.
- [OFFLINE-VERIFIED] PC #1 deployment: three process checks returned zero. Backup `Zomboid/backups/knoxquest-phase26-20261226-224422/` contains the previous mod and approvals. All 22 source files match the installation. Inter and OFL match the backup. Only the active KnoxQuest hash changed; the other 256 entries and file formatting remained byte-identical. Installed pack validation and all 24 core groups passed.
- [UNVERIFIED] Retest first clicks, SP and MP cursor release/recapture with and without client Lua, PinnedHUD click-through, FrameGen ordering and Arc B580 frame times. GTX 1060 testing is pending. See [cursor audit](API_CONTRACT_ZB_B4223.md#5-phase-2-client-only-mp-cursor-decision).

---

## Phase Roadmap & Gates

- [x] **Phase 0: Repository Bootstrap & Read-Only Audit** `[OFFLINE-VERIFIED]`
  - [x] Verify `opencode` version (`v2.6.7`) and generate matching v2 `opencode.jsonc` + `.opencode/agents/*.md`
  - [x] Audit PZ `42.23.0` (`projectzomboid.jar`, Zulu JRE `25.0.5.1`), ZombieBuddy `2.3.4` (`JavaModInfo`), and offline weaving pattern
  - [x] Audit `Project Viewpoint 0.1.7.2` (`ImGuiFrame`, `ImGuiKeys`, `Patch_FrameSwap`, `FP.cursorMode`, `GamePopups`), `DeadCountyNights`, and `ArcFrame`
  - [x] Audit B42.23.0 hook targets & `UnifiedCarts` item replacements (`UnifiedCarts.Wheelbarrow` / `WoodenWheelbarrow`, `UnifiedCarts.GardenCart`)
  - [x] Create clean OSS repository, schemas, `example_pack`, docs suite, and `validate_all.py` / `make_review_packet.py`

- [x] **Phase 0.5: Finalize Identity (`KnoxQuest`) & Multi-Agent Parity** `[OFFLINE-VERIFIED]`
  - [x] Rename repository, Mod ID, Java package (`io.github.xhthc.knoxquest`), JAR (`KnoxQuest_Client.jar`), and repo slug (`xhthc/knoxquest`) cleanly
  - [x] Confirm `MIT` license and primary Cyrillic OFL-1.1 font `Inter` (optional `Noto Sans`) in `docs/DECISIONS.md` (`ADR-004`)
  - [x] Upgrade `.opencode/agents/astra-ui.md` -> `.opencode/agents/astra-coder.md` with full peer-coder write access inside repo; keep `reviewer.md` strictly read-only
  - [x] Add ArcFrame-style evidence tags and `## Active Baton` handoff protocol

- [ ] **Phase 1: Client ImGui Host & External JSON Vertical Slice**
  - [x] Deterministic `scripts/build_java.ps1` + synced `java/build.gradle` + pure Java unit tests `[OFFLINE-VERIFIED]`
  - [x] External JSON loader (`theme.json`, `example_pack`, EN/RU `IG_UI.json`) + `AtomicReference<RenderSnapshot>` + `Ctrl+R` hot-reload `[OFFLINE-VERIFIED]`
  - [x] Isolated `ImGuiContext` + `ImGuiImplGl3("#version 130")` on `Display.update(boolean)` `@OnEnter` (`strictMatch = true`, non-recursive) with context/FBO save-restore + `Core.isImGui()` guard `[OFFLINE-VERIFIED]`
  - [x] Interactive 4-node DAG canvas (`F9`, pan/zoom-to-cursor, frustum culling, shapes, `Texture.getID()` icons, drawer + mock `CHECKMARK`, `Ctrl+Shift+D` diagnostics) `[OFFLINE-VERIFIED]`
  - [x] Viewpoint `0.1.7.2` cursor unlock Lua anchor + mouse/keyboard capture gating + `Esc` close `[OFFLINE-VERIFIED]` *(runtime interaction & MP client-only Java fallback `[UNVERIFIED]`)*
  - [x] Offline `PatchEngine.applyPatches("io.github.xhthc.knoxquest", cl)` smoke test passing (`3/3` targets transformed + ASM exact-overload verification, `0` errors) `[OFFLINE-VERIFIED]`
  - [ ] Live GPU smoke test on Intel Arc B580 (with Viewpoint + ArcFrame) and GTX 1060 6GB `[UNVERIFIED]`

- [x] **Phase 2: Knox Field Atlas preview** [OFFLINE-VERIFIED]
  - [x] 2.1: manifests, `requiresMods`, progression, deterministic layout, Kahlua and pack validation
  - [x] 2.2: fullscreen canvas, chain focus, chapter rail, dossier, search and filters
  - [x] 2.3: pinned HUD, notifications, vanilla showcase, MP modal guard and weaving
  - [x] 2.6.1: input, shapes, history, client preferences, presets, markup, bonuses, conditional zones, schedules and emergency items
  - [x] 2.6.2: sliding rail, icon strip, quest modal, dependency lists, search, settings, guide and HUD
- [x] **Phase 3: Lua authority, intent bridge, gameplay trackers and external pack discovery** [OFFLINE-VERIFIED]
- [x] **Phase 4: Team distribution, repeat rules and emergency items** [OFFLINE-VERIFIED]
- [ ] **Phase 4: SP and dedicated MP acceptance** [UNVERIFIED]
- [x] **Phase 4.5: Native book presets and Cyrillic typography** [OFFLINE-VERIFIED]
- [x] **Phase 4.6: Full-height book, collection, sequences and branch limits** [OFFLINE-VERIFIED]
- [x] **Phase 5: Authoring, draft publication and vanilla survival guide** [OFFLINE-VERIFIED]
- [ ] **Phase 5: In-game SP acceptance, dedicated server soak and release** [UNVERIFIED]

---

## Confirmed Decisions (Phase 0.5)

1. **Public Name & Slug:** `KnoxQuest` (`xhthc/knoxquest`), Mod ID `KnoxQuest`, package `io.github.xhthc.knoxquest`, JAR `mod/42/media/java/client/KnoxQuest_Client.jar`.
2. **License:** `MIT`.
3. **Cyrillic fonts:** [OFFLINE-VERIFIED] ADR-011 supersedes this choice. PT Sans Narrow Bold and IBM Plex Sans Regular/SemiBold are the default. Inter remains a legacy fallback.
4. **Multi-Agent Parity:** `astra-coder` holds full peer-coder write access inside the repo; `reviewer` remains strictly read-only.

---

## Client JAR SHA-256 Log (`mod_approvals.json` Hygiene)

| Date (UTC) | Commit / Version | JAR Filename | SHA-256 | Notes |
| --- | --- | --- | --- | --- |
| — | Phase 0.5 (`0.1.0-alpha`) | `KnoxQuest_Client.jar` | *(not built yet)* | Rename + peer-coder parity |
| 2026-12-25 | Phase 1 (`0.1.0-alpha`) | `KnoxQuest_Client.jar` | `7658106182483998a22f19d80e8e93a49d61af83f41b341cbbd4bdceb97834c2` | `50,871` bytes; `--release 21`; deterministic; `3/3` ZB 2.3.4 weave `[OFFLINE-VERIFIED]` *(superseded: `Patch_DisplayUpdate` missed `(Z)V`)* |
| 2026-12-25 | Phase 1 fix1 (`0.1.0-alpha`) | `KnoxQuest_Client.jar` | `63302eb70cbb134d7e82200c8e4e01d1d41a26663a427b3f54be7fbf136d6cbc` | `50,844` bytes; `--release 21`; deterministic; explicit `Display.update(Z)V` + ASM weave assertions `[OFFLINE-VERIFIED]` *(superseded)* |
| 2026-12-25 | Phase 1 fix2 (`0.1.0-alpha`) | `KnoxQuest_Client.jar` | `e940a7a3cfca2dc7f86d982291d30c711ec49607e928970203da456a9078337f` | `50,840` bytes; `--release 21`; deterministic; `one_completed` + `GL_DRAW_FRAMEBUFFER` + 6/6 `CoreUnitTests` + 3/3 ZB 2.3.4 ASM weave `[OFFLINE-VERIFIED]` (awaiting coordinator deploy) |
| 2026-12-26 | Phase 2.1 | `KnoxQuest_Client.jar` | `28e88fbb1c9a8771310589725580ca1975ce803e83d9afb339f54f34ea42b894` | 81,884 bytes; 8 core groups, 3 ASM targets [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 2.2 | `KnoxQuest_Client.jar` | `4394b04fc0e502940fbd771788b400efc290726edd27beeb3ab1ddcfb31fc778` | 95,740 bytes; 9 core groups, 3 ASM targets [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 2.3 | `KnoxQuest_Client.jar` | `3bf1f38419e7628c64ad2571580318049de1711158161c59a837358a6b084c2b` | 99,446 bytes; 12 core groups, 4 ASM targets [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 2.6.1 | `KnoxQuest_Client.jar` | `3aa87eaf14c3d80212c7b5fc936d2f74b3451712ab83e58ce45f60034e94656f` | 115,543 bytes; 22 core groups, 4 ASM targets [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 2.6.2 | `KnoxQuest_Client.jar` | `2ab0365419e39be4d4a1d3747d242260b6e54d2a54909cdb0abbb9292c14c561` | 125,469 bytes; 24 core groups, 4 ASM targets [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 3.2 | `KnoxQuest_Client.jar` | `744f1dd9dec9f24603a08582ce352b97970a33777427c849898b813aba612fb0` | 131,359 bytes; 26 core groups, Kahlua, 4 ASM targets [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 3.3 | `KnoxQuest_Client.jar` | `0d0e4f3e4f66b53245269bc66a73f0147e0f41213e7b04ca1d314589f5a00632` | 134,146 bytes; 28 core groups, Kahlua, 4 ASM targets; PC #1 [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 4 | `KnoxQuest_Client.jar` | `101bc97088daa642e5ec7ba702ac617f65e220ce3af60421d803939eb811395c` | 140,747 bytes; 31 core groups, Kahlua, 4 ASM targets, zero JSON [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 4.5 | `KnoxQuest_Client.jar` | `455a079542d90b53a206b6913b5c1659fb32eb028d461c1e7ae139e7df8c3d8d` | 145,278 bytes; 33 core groups, Kahlua, 4 ASM targets, zero JSON [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 4.6.1 | `KnoxQuest_Client.jar` | `4ac662d3c8b8c436107e95a6f4db8dce555856d85a8fa30b61f16d616c148f10` | 151,602 bytes; 37 core groups, 4 ASM targets, zero JSON [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 4.6.2 | `KnoxQuest_Client.jar` | `8caab419c618620ec29db9c752e19d2dd714580724f6d58c2c27a5cf28e324c7` | 156,607 bytes; 59 classes, 44 core groups, Kahlua, 4 ASM targets, zero JSON [OFFLINE-VERIFIED] |
| 2026-12-26 | Phase 4.6 review fixes | `KnoxQuest_Client.jar` | `5b2f1cc1c1ffe0a195275496707aa9cf37e661ec1476fef9e23574e91b55d244` | 156,894 bytes; 59 classes, 44 core groups, Kahlua, 4 ASM targets, zero JSON [OFFLINE-VERIFIED] |
| 2026-12-27 | Phase 5 editor and publication | `KnoxQuest_Client.jar` | `ffd871e37d4b578e504453026106be29abe7472d4cff3934d5ccd17248997be0` | 224,435 bytes; 68 classes, 61 core groups, Kahlua, 4 ASM targets, zero JSON [OFFLINE-VERIFIED] |
| 2026-12-27 | Phase 5.1 bridge and quest book | `KnoxQuest_Client.jar` | `0b1bf25d9e7235a8a7ff7645fb52732cabb9d72511e00c28a42d6cef72820d2e` | 224,536 bytes; 68 classes, 61 core groups, Kahlua, real Exposer, 4 ASM targets, zero JSON [OFFLINE-VERIFIED] |
| 2026-12-27 | Phase 5.2 loot delivery and context isolation | `KnoxQuest_Client.jar` | `15c46464b77cde783ee7aae7deaa81404bc2ea8dd393d8c3d740b6a37f3123ae` | 226,302 bytes; 62 core groups, Kahlua, real Exposer, 4 ASM targets, two native init orders, zero JSON [OFFLINE-VERIFIED] |
