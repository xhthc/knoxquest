# QuestBook Project Status

**Current Phase:** Phase 0 — Bootstrap & Read-Only Technical Audit (**Complete**)
**Next Milestone:** Phase 1 — Client ImGui Host Spike + Viewpoint/Arc Live Verification

---

## Phase Roadmap & Gates

- [x] **Phase 0: Repository Bootstrap & Read-Only Audit**
  - [x] Verify `opencode` version (`v2.6.7`) and generate matching v2 `opencode.jsonc` + `.opencode/agents/*.md`
  - [x] Audit PZ `42.23.0` (`projectzomboid.jar`, Zulu JRE `25.0.5.1`), ZombieBuddy `2.3.4` (`JavaModInfo`), and offline weaving pattern
  - [x] Audit `Project Viewpoint 0.1.7.2` (`ImGuiFrame`, `ImGuiKeys`, `Patch_FrameSwap`, `FP.cursorMode`, `GamePopups`), `DeadCountyNights`, and `ArcFrame`
  - [x] Audit B42.23.0 hook targets & `UnifiedCarts` item replacements (`UnifiedCarts.Wheelbarrow` / `WoodenWheelbarrow`, `UnifiedCarts.GardenCart`)
  - [x] Create clean OSS repository, schemas, `example_pack`, docs suite, and `validate_all.py` / `make_review_packet.py`
  - [ ] Owner confirms open decisions below before Phase 1 coding starts

- [ ] **Phase 1: Client ImGui Host & RenderThread Bridge (MVP Skeleton)**
  - [ ] Isolated `ImGuiContext` + `ImGuiImplGl3` host on `Display.update` `@OnEnter` with context/FBO save-restore
  - [ ] Cyrillic OFL-1.1 font loading (`0x0020..0x00FF`, `0x0400..0x04FF`)
  - [ ] Viewpoint `0.1.7.2` cursor unlock + mouse/keyboard capture gating + `Esc` close
  - [ ] Offline `PatchEngine.applyPatches("io.github.questbook", cl)` smoke test passing
  - [ ] Live GPU smoke test on Intel Arc B580 (with Viewpoint + ArcFrame) and GTX 1060 6GB

- [ ] **Phase 2: Pure Lua Authoritative Server & Task/Reward Engine**
  - [ ] External JSON pack loader & schema-validated DAG registry (`lua/shared/`)
  - [ ] Intent protocol (`request_sync`, `submit_task`, `claim_reward`, `claim_all`) + `username`-keyed `ModData` persistence
  - [ ] Event-driven task listeners (kill, XP, item/fluid submit, craft, build, animal, repair, eat, read, heal, fish, farm, harvest, drive, visit, checkmark)
  - [ ] Reward dispensers (`item`, `xp`, `choice`, `loot_crate`, `title` opt-in, `map_reveal`, `map_pin`) + anti-dupe tests

- [ ] **Phase 3: Graph Canvas UI & Design Polish (Astra UI)**
  - [ ] Pan/zoom `ImDrawList` DAG canvas, 6 node shapes, item icons via `Texture.getID()`
  - [ ] Chapter rail, detail drawer, search/filter, `Claim All`, reduced-motion mode, hot-reload `theme.json`

- [ ] **Phase 4: Edit Mode (`draft -> publish`) & Authoring Tools**
  - [ ] Admin/SP node drag, edge edit, inspector, DAG validation, `draft -> publish` sync

- [ ] **Phase 5: Companion Pack Migration & Public Release**
  - [ ] Build external `CoopPack_QuestPack` converter (outside this repo) with `UnifiedCarts` fixes
  - [ ] Dedicated server MP soak test & public v1.0 release

---

## Open Decisions for Owner

1. **Final public name / GitHub slug:** Confirm `QuestBook` (repo `QuestBook` or `pz-questbook`) vs. alternative name.
2. **Open-source license:** Confirm `MIT` (currently in `LICENSE`) vs. `Apache-2.0`.
3. **Cyrillic OFL-1.1 font choice:** Pick `Inter` vs. `Noto Sans` (or another OFL-1.1 font) for `mod/42/media/fonts/`.
4. **Astra UI next step:** Confirm whether Astra should refine `docs/DESIGN_SYSTEM.md` + `theme.json` tokens next, or wait until Phase 1 ImGui host window is live.

---

## Client JAR SHA-256 Log (`mod_approvals.json` Hygiene)

| Date (UTC) | Commit / Version | JAR Filename | SHA-256 | Notes |
| --- | --- | --- | --- | --- |
| — | Phase 0 (`0.1.0-alpha`) | `QuestBook_Client.jar` | *(not built/committed yet)* | Phase 0 bootstrap only; no `@Patch` hooks |
