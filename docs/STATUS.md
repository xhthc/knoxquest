# KnoxQuest Project Status

**Current Phase:** Phase 2.2 [OFFLINE-VERIFIED] Knox Field Atlas.
**Next Milestone:** Phase 2.3 HUD, notifications, showcase and cursor audit.

> **Evidence Tags:** `[LIVE-VERIFIED]` (in-game PZ 42.23.0 + logs), `[TESTER-CLAIM]` (tester report awaiting log repro), `[OFFLINE-VERIFIED]` (`javap`/unit tests/offline `PatchEngine.applyPatches`), `[UNVERIFIED]` (untested runtime behavior).

---

## Active Baton

- [OFFLINE-VERIFIED] Phase 2.2: fullscreen atlas and dossier. Native ImGui CPU draw data inspected at 1366x768 with Inter and placeholder icons. Phase 1 notes below are historical.

- **Owner / Current Lead:** Ready for **Owner Live Test** on PC #1 OR **`astra-coder`** handoff (Phase 1 triage / Phase 2 UI polish & Lua server).
- **Active Milestone:** Phase 1 Live Verification (`KnoxQuest_Client.jar` SHA-256 `e940a7a3cfca2dc7f86d982291d30c711ec49607e928970203da456a9078337f`, `50,840` bytes).
- **What Just Landed (`[OFFLINE-VERIFIED]`):**
  - Fixed `SnapshotStore.evaluateState` prerequisite mode from `"any_completed"` to `"one_completed"` (matching `SPEC.md` and `chapter.schema.json`), and added `testDependencyRequirements` in `CoreUnitTests` covering `one_completed` (0 done -> LOCKED, 1 completed -> AVAILABLE, 1 claimed -> AVAILABLE) and `all_completed`.
  - Fixed `KnoxQuestOverlay.renderIsolatedFrame` to bind `GL30.GL_DRAW_FRAMEBUFFER` instead of `GL30.GL_FRAMEBUFFER` (matching `GL_DRAW_FRAMEBUFFER_BINDING` save/restore so `GL_READ_FRAMEBUFFER_BINDING` is never clobbered).
  - Previously landed (`[OFFLINE-VERIFIED]`): fixed `Patch_DisplayUpdate` overload mismatch against ZombieBuddy `2.3.4` (`Display.update(Z)V`, `strictMatch = true`), audited `Patch_MouseUpdate` / `Patch_KeyboardState`, hardened `OfflineWeaveSmokeTest` with ASM exact-overload assertions, and documented the overload trap in `docs/API_CONTRACT_ZB_B4223.md` and `docs/DECISIONS.md`.
- **Next Concrete Action:**
  1. Owner runs manual live test on PC #1: confirm `[KnoxQuest] Patch_DisplayUpdate active on Display.update(boolean)` in `DebugLog.txt` / `console.txt`, verify `F9` opens/closes the overlay, test pan/zoom/`Ctrl+R`/click/`Inter-Regular.ttf` Cyrillic, and check Arc B580 frame time + Viewpoint FrameGen ordering.
  2. **Queued Follow-Up — MP Client-Only Viewpoint Cursor Unlock (`[OFFLINE-VERIFIED]` analysis, kept out of this minimal fix so `F9` opening is verified first):**
     - When joining an MP server without `KnoxQuest` in `Mods=`, PZ skips `KnoxQuest_Bridge.lua` (so the Lua `ISLiteratureUI` popup anchor never loads).
     - `javap` of `Viewpoint.jar` (`viewpoint.FP`, `viewpoint.input.Look`, `viewpoint.interact.GamePopups`) shows `Look.wantCapture = !FP.cursorMode && !player.isDead() && !UIManager.isModalVisible() && !View.cursorHeld`, and `Look.poll` forces `GLFW_CURSOR_DISABLED` every frame while `wantCapture == true` (so calling `GLFW_CURSOR_NORMAL` from RenderThread would fight Viewpoint).
     - Mutating `UIManager.getUI()`/`toAdd`/`toRemove` from RenderThread is unsafe (`ArrayList` is MainThread-only). Once `F9` opening is `[LIVE-VERIFIED]`, add a clean, fail-closed MainThread cursor unlock fallback (either dispatching a lightweight Java `UIElement` with `Type = "ISLiteratureUI"` on MainThread via `Mouse.update()` when Lua bridge is inactive, or a gated modal check after auditing vanilla `UIManager.isModalVisible()` callers) without touching `Viewpoint.jar`.
- **Open Runtime Risks (`[UNVERIFIED]`):**
  - `Display.update(boolean)` patch ordering relative to Viewpoint `FrameGenPass.presenting()` when FrameGen is active on Arc B580 / GTX 1060.
  - Viewpoint `FP.cursorMode()` unlock/relock on SP/MP (especially client-only MP servers without `KnoxQuest` in `Mods=`, plus `ProjectViewpointQOL` interaction).
  - Item icon `Texture.getID()` atlas UV rendering on first frame before inventory textures warm up.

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

- [ ] **Phase 2: Pure Lua Authoritative Server & Task/Reward Engine**
  - [ ] External JSON pack loader & schema-validated DAG registry (`lua/shared/`)
  - [ ] Intent protocol (`request_sync`, `submit_task`, `claim_reward`, `claim_all`) + `username`-keyed `ModData` persistence
  - [ ] Event-driven task listeners (kill, XP, item/fluid submit, craft, build, animal, repair, eat, read, heal, fish, farm, harvest, drive, visit, checkmark)
  - [ ] Reward dispensers (`item`, `xp`, `choice`, `loot_crate`, `title` opt-in, `map_reveal`, `map_pin`) + anti-dupe tests

- [ ] **Phase 3: Graph Canvas UI & Design Polish (Astra Coder)**
  - [ ] Pan/zoom `ImDrawList` DAG canvas polish, 6 node shapes, item icons via `Texture.getID()`
  - [ ] Chapter rail, detail drawer, search/filter, `Claim All`, reduced-motion mode, hot-reload `theme.json`

- [ ] **Phase 4: Edit Mode (`draft -> publish`) & Authoring Tools**
  - [ ] Admin/SP node drag, edge edit, inspector, DAG validation, `draft -> publish` sync

- [ ] **Phase 5: Companion Pack Migration & Public Release**
  - [ ] Build external `CoopPack_QuestPack` converter (outside this repo) with `UnifiedCarts` fixes
  - [ ] Dedicated server MP soak test & public v1.0 release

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
