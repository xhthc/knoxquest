# QuestBook Architecture

## 1. High-Level Topology: Hybrid Java/ImGui Client + Pure Lua Server

```
+---------------------------------------------------------+
|                   CLIENT (PZ 42.23.0)                   |
|                                                         |
|  [External JSON Packs + theme.json] (mod/42/media/data) |
|                    |  (hot-reloadable, outside JAR)     |
|                    v                                    |
|  [Java Client: QuestBook_Client.jar (ZombieBuddy 2.3.4)]|
|    - Isolated ImGuiContext + ImGuiImplGl3 (RenderThread)|
|    - ImDrawList DAG Canvas, Inspector, Edit Mode        |
|    - Item Icon Texture Bridge (Texture.getID())         |
|    - Thin Lua Bridge (Exposer / EventsAPI)              |
|                    ^                                    |
|                    |  (Client-side Lua mirror)          |
|  [Lua Client: mod/42/media/lua/client/]                 |
|    - Keybind & minimal modal anchor (Viewpoint-safe)    |
|    - Sends intents via sendClientCommand(...)           |
|    - Receives snapshots/deltas via OnServerCommand      |
+----------------------------|----------------------------+
                             |  PZ MP Net / SP Local Bridge
                             v
+---------------------------------------------------------+
|             DEDICATED SERVER (PURE LUA ONLY)            |
|     (ZombieBuddy skips media/java/client/ on server)    |
|                                                         |
|  [Lua Shared: mod/42/media/lua/shared/]                 |
|    - Pack registry & schema-validated DAG model         |
|    - Pure 7-bit ASCII, Kahlua / Lua 5.1 compliant       |
|                                                         |
|  [Lua Server: mod/42/media/lua/server/]                 |
|    - OnClientCommand intent validator                   |
|    - Event-driven task listeners (kill/XP/craft/etc.)   |
|    - Atomic anti-dupe reward dispenser                  |
|    - ModData persistence keyed by username              |
|    - Admin Edit Mode draft -> publish pipeline          |
+---------------------------------------------------------+
```

## 2. Why This Split Works

1. **Zero Java on Dedicated Server:** ZombieBuddy `2.3.4` (`JavaModInfo.validateAndCreate`) automatically skips `media/java/client/*` on dedicated servers. Server owners do not need ZombieBuddy or JAR approvals on headless Linux/Windows servers.
2. **Zero Approval Churn (`mod_approvals.json`):** `QuestBook_Client.jar` contains **only engine code**. All quest graphs, reward tables, layouts, and `theme.json` live in external files under `media/data/` (and in third-party Quest Pack mods). Editing quests never changes the client JAR SHA-256.
3. **60+ FPS Graph Rendering:** Dear ImGui `ImDrawList` (already bundled inside PZ 42.23.0's `projectzomboid.jar` + `imgui-java64.dll`) renders hundreds of nodes, smooth bezier/orthogonal links, pan/zoom, and item textures without Kahlua/ISUI layout lag.
4. **Coexistence with Viewpoint `0.1.7.2` & ArcFrame:** Client ImGui runs in its own isolated `ImGuiContext` with strict context + FBO save/restore on `Display.update` (RenderThread) — see `docs/API_CONTRACT_ZB_B4223.md` and `ADR-005`.

## 3. External JSON Pack Discovery & Hot-Reload

1. **Discovery Order:**
   - Base engine default theme: `QuestBook/42/media/data/theme.json`
   - Built-in demo pack (disabled automatically if an external pack registers or if configured off): `QuestBook/42/media/data/example_pack/`
   - External Quest Pack mods: Any enabled mod providing `media/data/questbook_pack/` (or registering via `QuestBook.registerPack(packManifest)` in `lua/shared/`).
2. **Hot-Reload Flow (Dev & Edit Mode):**
   - Theme hot-reload (`theme.json`): Client re-reads JSON and updates ImGui color/sizing tokens in place (font atlas rebuilds only if `font_file` or pixel sizes changed).
   - Pack hot-reload (`draft -> publish`): Admin edits graph in Edit Mode -> saves draft JSON -> validates DAG (acyclic, valid refs) -> publishes -> server increments `packRevision` and broadcasts `pack_reloaded` to connected clients.

## 4. Threading & Lifecycle Discipline

- **MainThread (PZ Simulation / Lua):** Handles `OnClientCommand`, `OnServerCommand`, task events, `Core.EndFrameUI()`, and pushes immutable UI snapshots into a thread-safe atomic reference for the renderer.
- **RenderThread (OpenGL Context Owner):** Reads the latest immutable UI snapshot, renders `ImGui` onto FBO `0` inside `Display.update` `@OnEnter`, and enqueues user intents (`claim`, `submit`, `close`, `draft_edit`) back into a lock-free queue drained by MainThread on the next tick.
- **Texture Resolution (`Texture.getID()`):** Resolved lazily and cached on the RenderThread (or checked for valid positive GL texture ID before calling `ImDrawList.addImage`).
