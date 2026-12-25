# AGENTS.md — QuestBook Project Constitution

Every human contributor and AI agent working in this repository MUST follow these rules.

## 1. Language & Communication

- **Chat with repository owner:** Russian.
- **Engineering artifacts (code, docs, comments, schemas, commit messages, PRs):** English.
- **Localized game strings:** Store in `mod/42/media/lua/shared/Translate/{EN,RU}/IG_UI.json` (UTF-8 JSON), never embedded in `.lua` source.

## 2. Clean-Room, Trademark & Open-Source Safety

- **Trademark safety:** Use `QuestBook` (`io.github.questbook`). Never reference third-party quest mod trademarks or copy third-party code, textures, icons, or logos.
- **Zero proprietary binaries or secrets:** NEVER commit `projectzomboid.jar`, `ZombieBuddy.jar`, `lwjgl*.jar`, `imgui*.jar`, built `*.jar` outputs, proprietary `.ttf`/`.otf` fonts, `gradle.properties`, `mod_approvals.json`, `console.txt`, `.env`, API keys, private IPs, or personal user paths.
- **Engine vs. Quest Pack isolation:** This repository is the **public generic engine**. NEVER hardcode modpack-specific item IDs, server names, or private quest trees inside the engine. External packs live outside this repo (or in `example_pack` using strictly vanilla PZ items).

## 3. Hard Technical Invariants

1. **Pure 7-bit ASCII in all `.lua` files:** Every byte in every `.lua` file must be `0x00..0x7F`. All Cyrillic/Unicode text belongs in `Translate/<LANG>/*.json`.
2. **Kahlua / Lua 5.1 only:** Never use Lua 5.2+ features (`//` floor division, `goto`, bitwise `&`/`|`/`~`/`<<`/`>>`, `table.pack`, `string.unpack`).
3. **Zero `OnPlayerUpdate` inventory scans:** Never iterate full player inventories per tick. Use event-driven hooks + explicit intent submission (`submit` / `claim`).
4. **External JSON outside the client JAR:** All quest graphs, chapter groups, reward tables, layouts, and `theme.json` live under `mod/42/media/data/` (never packed inside `QuestBook_Client.jar`) so quest edits cause **zero** SHA-256 churn in `mod_approvals.json`.
5. **Thin, fail-closed `@Patch` hooks:** Keep ZombieBuddy advice classes tiny, wrap risky reflection/GL paths in fail-closed guards, and verify every patch with offline `PatchEngine.applyPatches` smoke tests before live testing.
6. **No competing ImGui context or GLFW hijack:** Follow `docs/API_CONTRACT_ZB_B4223.md` and `ADR-005` — use an isolated `ImGuiContext` + `ImGuiImplGl3` on the RenderThread with strict `ImGui.getCurrentContext()` and FBO save/restore, never install `ImGuiImplGlfw`, and chain GLFW char callbacks cleanly so Project Viewpoint `0.1.7.2`, ArcFrame (Intel Arc B580), DeadCountyNights, and GTX 1060 6GB coexist cleanly.
7. **Server-authoritative multiplayer:** Dedicated server runs **pure Lua** (`media/java/client/` is skipped by ZombieBuddy `2.3.4`). Clients send intents only; server validates ownership/inventory, keys persistence by `username`, and prevents reward duplication.

## 4. Deploy & Safety Gates

- **Stop-gate:** Never deploy files to local `Zomboid/mods/` while `ProjectZomboid64` is running.
- **Backup before deploy:** Always back up the target mod directory before copying updated files.
- **SHA-256 verification:** Record the built client JAR SHA-256 in `docs/STATUS.md` whenever Java code changes.
- **External boundaries:** Never touch sibling repos, Steam Workshop directories (`108600`), server `.ini` configs, or remote hosts from this repo.

## 5. Multi-Agent Session Workflow

- **Session start:** Read `docs/INDEX.md`, `docs/STATUS.md`, and `docs/DECISIONS.md` first.
- **Scoped sessions:** Start a fresh session per milestone/task. Do not drift into unrelated refactors.
- **Role boundaries:**
  - `neon-architect`: core Java/ZB, Gradle, Lua server/shared, schemas, scripts, CI, docs.
  - `astra-ui`: ImGui `ImDrawList` UI rendering, `theme.json`, `docs/DESIGN_SYSTEM.md`, UX polish.
  - `reviewer`: strictly read-only audit against `docs/SPEC.md`, `docs/DECISIONS.md`, security, Kahlua rules, and secret safety.
- **Session end:** Run `python scripts/validate_all.py --update-map`, update `docs/STATUS.md` and `docs/DECISIONS.md` (if decisions changed), and optionally run `python scripts/make_review_packet.py` for external review handoff.
