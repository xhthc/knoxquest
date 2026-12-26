# AGENTS.md — KnoxQuest Project Constitution

Every human contributor and AI agent working in this repository MUST follow these rules.

## 1. Language & Communication

- **Chat with repository owner:** Russian.
- **Engineering artifacts (code, docs, comments, schemas, commit messages, PRs):** English.
- **Localized game strings:** Store in `mod/42/media/lua/shared/Translate/{EN,RU}/IG_UI.json` (UTF-8 JSON), never embedded in `.lua` source.
- **Game UI:** Follow [pz-game-ui](.opencode/skills/pz-game-ui/SKILL.md) for ImDrawList work.
- **Quest text, Guide and README:** Use `no-ai-slop` for English and `avoid-ai-writing-russian` for Russian. Cut clichés and bureaucratese.
- **Reporting:** Lead with deviations. After two failed attempts at the same issue, stop and report both attempts and the evidence.

## 2. Clean-Room, Trademark & Open-Source Safety

- **Trademark safety:** Use `KnoxQuest` (`xhthc/knoxquest`, `io.github.xhthc.knoxquest`). Never copy third-party code, textures, icons, or logos, and never imply affiliation with FTB Team.
- **Zero proprietary binaries or secrets:** NEVER commit `projectzomboid.jar`, `ZombieBuddy.jar`, `lwjgl*.jar`, `imgui*.jar`, built `*.jar` outputs, proprietary `.ttf`/`.otf` fonts, `gradle.properties`, `mod_approvals.json`, `console.txt`, `.env`, API keys, private IPs, or personal user paths.
- **Engine vs. Quest Pack isolation:** This repository is the **public generic engine**. NEVER hardcode modpack-specific item IDs, server names, or private quest trees inside the engine. External packs live outside this repo (or in `example_pack` using strictly vanilla PZ items).

## 3. Hard Technical Invariants

1. **Pure 7-bit ASCII in all `.lua` files:** Every byte in every `.lua` file must be `0x00..0x7F`. All Cyrillic/Unicode text belongs in `Translate/<LANG>/*.json`.
2. **Kahlua / Lua 5.1 only:** Never use Lua 5.2+ features (`//` floor division, `goto`, bitwise `&`/`|`/`~`/`<<`/`>>`, `table.pack`, `string.unpack`).
3. **Zero `OnPlayerUpdate` inventory scans:** Never iterate full player inventories per tick. Use event-driven hooks + explicit intent submission (`submit` / `claim`).
4. **External JSON outside the client JAR:** All quest graphs, chapter groups, reward tables, layouts, and `theme.json` live under `mod/42/media/data/` (never packed inside `KnoxQuest_Client.jar`) so quest edits cause **zero** SHA-256 churn in `mod_approvals.json`.
5. **Thin, fail-closed `@Patch` hooks:** Keep ZombieBuddy advice classes tiny, wrap risky reflection/GL paths in fail-closed guards, and verify every patch with offline `PatchEngine.applyPatches` smoke tests before live testing.
6. **No competing ImGui context or GLFW hijack:** Follow `docs/API_CONTRACT_ZB_B4223.md` and `ADR-005` — use an isolated `ImGuiContext` + `ImGuiImplGl3` on the RenderThread with strict `ImGui.getCurrentContext()` and FBO save/restore, never install `ImGuiImplGlfw`, and chain GLFW char callbacks cleanly so Project Viewpoint `0.1.7.2`, ArcFrame (Intel Arc B580), DeadCountyNights, and GTX 1060 6GB coexist cleanly.
7. **Server-authoritative multiplayer:** Dedicated server runs **pure Lua** (`media/java/client/` is skipped by ZombieBuddy `2.3.4`). Clients send intents only; server validates ownership/inventory, keys persistence by `username`, and prevents reward duplication.

## 4. Deploy & Safety Gates

- **Stop-gate:** Never deploy files to local `Zomboid/mods/` while `ProjectZomboid64` is running.
- **Backup before deploy:** Always back up the target mod directory before copying updated files.
- **SHA-256 verification:** Record the built client JAR SHA-256 in `docs/STATUS.md` whenever Java code changes.
- **External boundaries:** Never touch sibling repos, Steam Workshop directories (`108600`), server `.ini` configs, or remote hosts from this repo.

## 5. Evidence Tagging Discipline (ArcFrame-Style)

Every technical finding, API signature, and runtime behavior note in `docs/` and handoffs MUST carry one of these explicit tags:

- `[LIVE-VERIFIED]` — directly observed in a live Project Zomboid 42.23.0 session (with `console.txt` / GPU evidence).
- `[TESTER-CLAIM]` — reported by the owner/tester in live play, pending log/repro confirmation.
- `[OFFLINE-VERIFIED]` — verified via local `javap` / `jar tf`, unit tests, or offline `PatchEngine.applyPatches` weaving without launching PZ.
- `[UNVERIFIED]` — reasoned design or assumption not yet tested in live PZ (e.g., runtime frame-gen patch ordering, cursor lock interactions).

Never present `[OFFLINE-VERIFIED]` or `[UNVERIFIED]` results as live-verified.

## 6. Multi-Agent Session Workflow

- **Session start:** Read `docs/INDEX.md`, `docs/STATUS.md` (especially `## Active Baton`), `docs/DECISIONS.md`, and `docs/API_CONTRACT_ZB_B4223.md` first.
- **Scoped sessions:** Start a fresh session per milestone/task. Do not drift into unrelated refactors.
- **Role boundaries (peer-coder parity):**
  - `neon-architect`: peer lead coder — full repo write access (core Java/ZB, ImGui, Gradle/`build_java.ps1`, Lua, schemas, scripts, CI, docs).
  - `astra-coder`: peer lead coder — full repo write access (Java, `@Patch`, Gradle/`build_java.ps1`, ImGui `ImDrawList` UI, `theme.json`, Lua, tests, docs) so either coder can seamlessly lead any phase via `## Active Baton`.
  - `reviewer`: strictly read-only audit against `docs/SPEC.md`, `docs/DECISIONS.md`, security, Kahlua rules, honest evidence tags, and secret safety.
- **Session end:** Run `python scripts/validate_all.py --update-map`, run `powershell -ExecutionPolicy Bypass -File scripts/build_java.ps1` (when Java/build files changed), update `docs/STATUS.md` (`## Active Baton` + SHA-256 log) and `docs/DECISIONS.md` (if decisions changed), and optionally run `python scripts/make_review_packet.py` for external review handoff.
