# Architecture Decision Records (ADRs)

All major architectural choices are recorded here. Do not silently reverse an ADR without adding a superseding entry.

---

## ADR-001: Hybrid Java/ImGui Client + Pure Lua Authoritative Server
- **Status:** Accepted
- **Context:** Pure Lua/ISUI struggles with smooth pan/zoom DAG rendering of 100–600+ nodes, while running Java on dedicated servers complicates deployment and requires server-side ZombieBuddy setup.
- **Decision:** Build the UI canvas and texture bridge in a client-only ZombieBuddy `2.3.4+` JAR (`media/java/client/QuestBook_Client.jar`) using PZ Build 42's bundled Dear ImGui (`imgui-java`), and keep all authoritative progression, validation, persistence, and reward logic in pure Lua (`media/lua/{shared,server}/`).
- **Consequences:** Dedicated servers automatically skip the client JAR (`JavaModInfo.validateAndCreate` skips `media/java/client/`). Client sends intents only; server prevents dupes and owns `ModData` keyed by `username`.

## ADR-002: External JSON Quest & Theme Data Outside Client JAR
- **Status:** Accepted
- **Context:** ZombieBuddy enforces SHA-256 approval of client JARs via `mod_approvals.json`. Packing quests, layouts, or themes inside the JAR would force players to re-approve the JAR after every quest tweak.
- **Decision:** Keep all `theme.json`, `chapter_groups.json`, `chapters/*.json`, and `reward_tables/*.json` files outside `QuestBook_Client.jar` under `media/data/` (and in external Quest Pack mods).
- **Consequences:** Zero approval churn when editing quests or themes; enables live hot-reload and Edit Mode (`draft -> publish`).

## ADR-003: Engine vs. Content Pack Isolation
- **Status:** Accepted
- **Context:** Public open-source contributors and third-party server owners need a clean, modpack-agnostic engine without hardcoded modded item IDs or private server campaigns.
- **Decision:** Keep the `QuestBook` repository strictly generic (engine + JSON schemas + default theme + minimal vanilla `example_pack`). Private or modpack-specific quest trees live in separate external Quest Pack mods (e.g. future `CoopPack_QuestPack`).
- **Consequences:** Clean CI validation without external mods; easy adoption by any PZ B42 community.

## ADR-004: Trademark-Safe Public Name, Package & License
- **Status:** Proposed / Working Default (Owner Confirmation Open)
- **Context:** Public release requires avoiding third-party trademarks (never use "FTB" in repo, Mod ID, or package names) and ensuring clean-room licensing for code and Cyrillic UI fonts.
- **Decision:** Use working name `QuestBook`, Mod ID `QuestBook`, Java package `io.github.questbook`, client JAR `media/java/client/QuestBook_Client.jar`, and MIT license (with `Apache-2.0` noted as an open alternative before first public release). UI font must be SIL OFL-1.1 (e.g. Inter or Noto Sans) with Cyrillic `0x0400..0x04FF`.
- **Consequences:** Clean-room, trademark-safe repository from commit 1. Any final rename (e.g. GitHub slug `pz-questbook` or alternate mod name) can be finalized before Phase 1 starts.

## ADR-005: Isolated ImGui Context & Viewpoint 0.1.7.2 / ArcFrame Coexistence
- **Status:** Accepted (Static Audit Verified; Live GPU Verification Pending in Phase 1)
- **Context:** Vanilla PZ 42.23.0 only initializes `Display.imGuiGl3` / `Display.imGuiGlfw` in `-debug` mode (`Core.isImGui()`). Project Viewpoint `0.1.7.2` runs its own isolated `ImGuiContext` + `ImGuiImplGl3("#version 130")` inside `Display.update()` `@OnEnter` (RenderThread) with explicit context + FBO save/restore and chained `glfwSetCharCallback`. DeadCountyNights and ArcFrame do not use ImGui.
- **Decision:** QuestBook creates its own isolated `ImGuiContext` + `ImGuiImplGl3("#version 130")` on the RenderThread (`Display.update` `@OnEnter`), NEVER installs `ImGuiImplGlfw`, chains `GLFW.glfwSetCharCallback`, strictly saves/restores `ImGui.getCurrentContext()` and `GL_DRAW_FRAMEBUFFER_BINDING` (binding FBO `0` during draw + calling `ImGui.freeDrawData`), and coordinates cursor unlock / input gating cleanly with PZ and Viewpoint `FP.cursorMode()`.
- **Consequences:** Zero competition with Viewpoint `SettingsWindow`, vanilla debug ImGui, DeadCountyNights `AfterHudless`, or ArcFrame compute barriers on Intel Arc B580 and GTX 1060 6GB.
