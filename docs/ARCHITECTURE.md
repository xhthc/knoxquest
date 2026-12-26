# KnoxQuest Architecture

## 1. Target topology [UNVERIFIED]

[OFFLINE-VERIFIED] Phase 2 runs a local client preview. The server protocol, game trackers, edit mode and rewards below are future work.

```
+---------------------------------------------------------+
|                   CLIENT (PZ 42.23.0)                   |
|                                                         |
|  [External JSON Packs + theme.json] (mod/42/media/data) |
|                    |  (hot-reloadable, outside JAR)     |
|                    v                                    |
|  [Java Client: KnoxQuest_Client.jar (ZombieBuddy 2.3.4)]|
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

## 2. Client boundaries [OFFLINE-VERIFIED]

1. **Zero Java on Dedicated Server:** ZombieBuddy `2.3.4` (`JavaModInfo.validateAndCreate`) automatically skips `media/java/client/*` on dedicated servers. Server owners do not need ZombieBuddy or JAR approvals on headless Linux/Windows servers.
2. **Zero Approval Churn (`mod_approvals.json`):** `KnoxQuest_Client.jar` contains **only engine code**. All quest graphs, reward tables, layouts, and `theme.json` live in external files under `media/data/` (and in third-party Quest Pack mods). Editing quests never changes the client JAR SHA-256.
3. **Graph rendering [OFFLINE-VERIFIED]:** The bundled ImGui binding builds draw lists for the canvas after frustum culling. In-game FPS and GPU cost remain [UNVERIFIED].
4. **Coexistence with Viewpoint `0.1.7.2` & ArcFrame:** Client ImGui runs in its own isolated `ImGuiContext` with strict context + FBO save/restore on `Display.update` (RenderThread) — see `docs/API_CONTRACT_ZB_B4223.md` and `ADR-005`.

## 3. External JSON Pack Discovery & Hot-Reload

1. **Discovery Order [OFFLINE-VERIFIED]:**
   - Base engine default theme: `KnoxQuest/42/media/data/theme.json`
   - `KnoxQuest/42/media/data/packs/*/pack.json` in descending priority, then ID. See [pack format](PACK_FORMAT.md) for active mod requirements and ID scope.
2. **Hot-Reload Flow (Dev & Edit Mode):**
   - [OFFLINE-VERIFIED] Ctrl+R reloads JSON and palette tokens. Font atlas changes require a restart.
    - [UNVERIFIED] Publication will validate the draft and DAG before broadcasting `packRevision` to clients.

### Phase 3 external discovery [UNVERIFIED]

Take a snapshot of `ZomboidFileSystem.getModIDs()` and resolve each active mod's own directory with `getModDir`. Enumerate `<modDir>/42/media/data/knoxquest_packs/<pack_id>/pack.json` alongside the built-in registry at load and explicit reload. Keep manifest priority, unique IDs, pack-local references and transactional publication. Resolve optional pack-local `lang/{EN,RU}.json` before engine fallback as specified in [pack format](PACK_FORMAT.md). Workshop packs and the private 624-quest `CoopPack_QuestPack` own their content and translations. They require no writes to the engine directory or its `IG_UI.json`.

[OFFLINE-VERIFIED] Phase 2.6 uses active IDs only for `requiresMods`. `ClientPrefs` reads `<cache>/KnoxQuest/prefs.json`. Pins, history, camera memory and progress last for the session. A chained GLFW callback records press coordinates between frames. The RenderThread processes chapter input before drawing the graph. The isolated ImGui host maps window input and framebuffer scale to the same logical coordinates.

## 4. Planned multiplayer threading [UNVERIFIED]

- **MainThread (PZ Simulation / Lua):** Handles `OnClientCommand`, `OnServerCommand`, task events, `Core.EndFrameUI()`, and pushes immutable UI snapshots into a thread-safe atomic reference for the renderer.
- **RenderThread (OpenGL Context Owner):** Reads the latest immutable UI snapshot, renders `ImGui` onto FBO `0` inside `Display.update` `@OnEnter`, and enqueues user intents (`claim`, `submit`, `close`, `draft_edit`) back into a lock-free queue drained by MainThread on the next tick.
- **Texture Resolution (`Texture.getID()`):** Resolved lazily and cached on the RenderThread (or checked for valid positive GL texture ID before calling `ImDrawList.addImage`).
