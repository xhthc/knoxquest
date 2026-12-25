# KnoxQuest Project Status

**Current Phase:** Phase 0.5 — Repo Finalization & Multi-Agent Parity (**Complete**)
**Next Milestone:** Phase 1 — Buildable ImGui Vertical Slice + Offline ZB 2.3.4 Weaving

> **Evidence Tags:** `[LIVE-VERIFIED]` (in-game PZ 42.23.0 + logs), `[TESTER-CLAIM]` (tester report awaiting log repro), `[OFFLINE-VERIFIED]` (`javap`/unit tests/offline `PatchEngine.applyPatches`), `[UNVERIFIED]` (untested runtime behavior).

---

## Active Baton

- **Owner / Current Lead:** `neon-architect` (peer handoff ready for `astra-coder`)
- **Active Milestone:** Phase 1 — Client ImGui Vertical Slice (`io.github.xhthc.knoxquest`)
- **Next Concrete Action:** Implement deterministic `scripts/build_java.ps1`, external JSON loader + immutable `RenderSnapshot`, fail-closed `@Patch` hooks (`Display.update`, input gating), isolated ImGui 4-node DAG canvas, minimal Lua Viewpoint cursor anchor, and pass offline ZB `2.3.4` weaving + unit tests.
- **Blockers / Open Risks:** `[UNVERIFIED]` Runtime `Display.update` patch ordering vs Viewpoint `FrameGenPass.presenting()`, Viewpoint `FP.cursorMode()` lock/restore, and Arc B580 / GTX 1060 frame time (awaiting owner live test after Phase 1 build).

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
  - [ ] Deterministic `scripts/build_java.ps1` + synced `java/build.gradle` + pure Java unit tests
  - [ ] External JSON loader (`theme.json`, `example_pack`, EN/RU `IG_UI.json`) + `AtomicReference<RenderSnapshot>` + `Ctrl+R` hot-reload
  - [ ] Isolated `ImGuiContext` + `ImGuiImplGl3("#version 130")` on `Display.update` `@OnEnter` with context/FBO save-restore + `Core.isImGui()` guard
  - [ ] Interactive 4-node DAG canvas (`F9`, pan/zoom-to-cursor, frustum culling, shapes, `Texture.getID()` icons, drawer + mock `CHECKMARK`, `Ctrl+Shift+D` diagnostics)
  - [ ] Viewpoint `0.1.7.2` cursor unlock + mouse/keyboard capture gating + `Esc` close
  - [ ] Offline `PatchEngine.applyPatches("io.github.xhthc.knoxquest", cl)` smoke test passing `[OFFLINE-VERIFIED]`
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
| — | Phase 0.5 (`0.1.0-alpha`) | `KnoxQuest_Client.jar` | *(not built yet)* | Rename + peer-coder parity; Phase 1 build next |
