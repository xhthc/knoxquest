# KnoxQuest Project Status

**Current Phase:** Phase 2, Knox Field Atlas [OFFLINE-VERIFIED].
**Next Milestone:** Phase 3 event-driven trackers and private companion pack migration [UNVERIFIED].

> **Evidence Tags:** `[LIVE-VERIFIED]` (in-game PZ 42.23.0 + logs), `[TESTER-CLAIM]` (tester report awaiting log repro), `[OFFLINE-VERIFIED]` (`javap`/unit tests/offline `PatchEngine.applyPatches`), `[UNVERIFIED]` (untested runtime behavior).

---

## Active Baton

- [OFFLINE-VERIFIED] Phase 2.3: `KnoxQuest_Client.jar`, 99,446 bytes, SHA-256 `3bf1f38419e7628c64ad2571580318049de1711158161c59a837358a6b084c2b`. Java 21 bytecode, 12 core test groups, four exact ZB weave targets. No data files inside the JAR.
- [OFFLINE-VERIFIED] Native ImGui draw data inspected at 1366x768 with local Inter and placeholder icons. All five chapters rendered. A separate 625-node, 1,200-edge fixture fit all nodes. The closed HUD frame reported no mouse, keyboard or modal capture. This does not measure live GPU performance.
- [OFFLINE-VERIFIED] `packs/example_pack/` contains 22 quests, three links, ten zones and 153 keys per locale including the UI. All 37 item types matched local vanilla item scripts. `CHECKMARK`, choices and claims are preview-only. Ctrl+Shift+D exposes simulation controls. No gameplay mutations.
- [OFFLINE-VERIFIED] PC #1: deployed `2fd6172` after the process count reached zero. Backup: `Zomboid/backups/knoxquest-phase2-20261226-213348/` (previous mod and approvals). All 21 source files match, Inter and OFL match the backup and the loose pack is absent. Only the approval hash matching the previous installed KnoxQuest JAR changed. All 256 other entries are byte-identical. Installed pack validation and 12 core groups passed.
- [OFFLINE-VERIFIED] Native ImGui input simulation covered search, hover, chapter camera memory, choice selection, Claim, Claim All, filtering, pinning and HUD positioning. The test used a separate preferences file.
- [UNVERIFIED] Live gate: F9 coverage, Inter and atlas UVs, cursor release/recapture in SP and MP with and without client Lua, click-through HUD and Arc B580 / GTX 1060 frame ordering. See [cursor audit](API_CONTRACT_ZB_B4223.md#5-phase-2-client-only-mp-cursor-decision).
- [UNVERIFIED] Phase 3: connect event-driven trackers through `ProgressStore`. Start the private `CoopPack_QuestPack` migration outside this repository. Phase 4: authoritative Lua intents, persistence by username and anti-duplication tests. Never ship preview actions as grants.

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
- [ ] **Phase 3: Live trackers and external pack migration** [UNVERIFIED]
- [ ] **Phase 4: Authoritative Lua server, validation and MP sync** [UNVERIFIED]
- [ ] **Phase 5: Authoring, draft publication, dedicated server soak and release** [UNVERIFIED]

---

## Confirmed Decisions (Phase 0.5)

1. **Public Name & Slug:** `KnoxQuest` (`xhthc/knoxquest`), Mod ID `KnoxQuest`, package `io.github.xhthc.knoxquest`, JAR `mod/42/media/java/client/KnoxQuest_Client.jar`.
2. **License:** `MIT`.
3. **Primary Cyrillic Font:** `Inter` (SIL OFL-1.1; `Noto Sans` optional alternative). Placed locally under `mod/42/media/fonts/`; never commit unverified binaries.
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
