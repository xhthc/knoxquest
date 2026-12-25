# API Contract: Project Zomboid Build 42.23.0 & ZombieBuddy 2.3.4

All entries below were verified statically via `jar tf` and `javap -p -c` against local Build `42.23.0` and Workshop artifacts during Phase 0. Items not yet verified live in-game are explicitly labeled **`UNVERIFIED (runtime)`**.

---

## 1. Runtime & Build Toolchain (Verified)

| Artifact | Verified Fact |
| --- | --- |
| Bundled PZ JRE | `<PZ_INSTALL_DIR>/jre64/bin/java.exe` -> OpenJDK `25.0.5.1` LTS (`Zulu25.38+201-CA`) |
| Local Host JDK | Eclipse Adoptium Temurin `25.0.5.1+2-LTS` |
| Bytecode Target Convention | `javac --release 21 -encoding UTF-8` (verified in existing local ZB 2.3.4 mods) |
| PZ Classpath | Single uber-JAR `<PZ_INSTALL_DIR>/projectzomboid.jar` (`68,781,008` bytes) |
| Bundled ImGui & LWJGL | Packaged **inside** `projectzomboid.jar`: `imgui.*`, `imgui.gl3.ImGuiImplGl3`, `imgui.glfw.ImGuiImplGlfw`, `imgui.ImDrawList`, `imgui.ImFontAtlas`, `imgui.ImFontGlyphRangesBuilder`, `org.lwjgl.*` (`1202` LWJGL class entries), plus native `<PZ_INSTALL_DIR>/imgui-java64.dll` |
| ZombieBuddy JAR | Workshop `3619862853` (`ZombieBuddy.jar`, SHA-256 `eb79b9876332010733a8e0d7ce4fe0377846059a9e28859029e2a0fb449f6cf2`, identical to copy in `<PZ_INSTALL_DIR>/ZombieBuddy.jar`) |
| Offline Weaving Entrypoint | `me.zed_0xff.zombie_buddy.PatchEngine.applyPatches(String pkgName, ClassLoader cl)` |

---

## 2. ZombieBuddy 2.3.4 `mod.info` & Server-Skip Contract (Verified)

Verified via `javap -p -c me.zed_0xff.zombie_buddy.JavaModInfo`:

- **Parsed keys (`parseModInfoFile`, case-insensitive prefix match, NO numeric suffixes):**
  - `javajarfile=`
  - `javapkgname=`
  - `zbversionmin=`
  - `zbversionmax=`
  - `javapreload=`
- **Client/Server automatic skip (`validateAndCreate`):**
  - Path containing `"media/java/client/"` -> logs `"Skipping client-only mod"` on dedicated servers.
  - Path containing `"media/java/server/"` -> logs `"Skipping server-only mod"` on clients.
- **Implication for KnoxQuest:** Placing `KnoxQuest_Client.jar` at `mod/42/media/java/client/KnoxQuest_Client.jar` guarantees dedicated servers run pure Lua without needing Java loading or JAR approvals.

---

## 3. Critical Audit: ImGui + Project Viewpoint 0.1.7.2 + DeadCountyNights + ArcFrame

### 3.1 Vanilla PZ 42.23.0 ImGui Ownership (Verified)
- `zombie.core.Core.isImGui()` returns `Core.debug && Core.imGui`.
- `org.lwjglx.opengl.Display` ONLY initializes `Display.imGuiGl3`, `Display.imGuiGlfw`, `ImGui.createContext()`, and `ImPlot.createContext()` when `Core.isImGui()` is `true` (i.e. `-debug` launch mode only).
- In normal gameplay (`Core.debug == false`), `Display.imGuiGl3 == null` and `Display.imGuiGlfw == null`.
- `Core.EndFrameUI()` (MainThread) calls `Display.imguiEndFrame()` (returns `null` when `!Core.isImGui()`) and only calls `SpriteRenderer.render(ImDrawData)` when `Core.debug == true`.

### 3.2 Project Viewpoint 0.1.7.2 (`Viewpoint.jar`, SHA-256 `2acbefd11a7676c28efa661d440967c75ae992156b6ea52b2b35b38597f7f4bc`)
Verified via `javap -p -c` on `viewpoint.platform.ImGuiFrame`, `viewpoint.platform.ImGuiKeys`, `viewpoint.Patch_FrameSwap`, `viewpoint.Patch_UiFrameEnd`, `viewpoint.Hooks`, `viewpoint.FP`, and `viewpoint.interact.GamePopups`:

1. **Isolated ImGui Context & GL3 Backend:**
   - `viewpoint.platform.ImGuiFrame` owns a private `ImGuiContext` and `ImGuiImplGl3("#version 130")`.
   - It **never** instantiates `ImGuiImplGlfw` (which would hijack PZ's GLFW callbacks).
   - It skips rendering completely when `Core.isImGui()` is `true`.
2. **RenderThread Hook & Context/FBO Save-Restore:**
   - `viewpoint.Patch_FrameSwap` patches `org.lwjglx.opengl.Display.update()` (`@OnEnter` -> `Hooks.frameSwapping()` -> `SettingsWindow.render()` -> `ImGuiFrame.draw(...)`, immediately before `FrameGenPass.presenting()`).
   - `ImGuiFrame.draw()` saves `prev = ImGui.getCurrentContext()`, sets its own context, builds/renders the frame, queries `GL_DRAW_FRAMEBUFFER_BINDING` (`36006`), binds FBO `0` (`GL_FRAMEBUFFER` `36009`), calls `backend.renderDrawData(drawData)` + `ImGui.freeDrawData(drawData)`, restores the previous FBO, and restores `ImGui.setCurrentContext(prev)` in `finally`.
3. **GLFW Input Handling:**
   - `ImGuiFrame.input()` polls `GLFW.glfwGetWindowSize`, `glfwGetFramebufferSize`, `glfwGetCursorPos`, `glfwGetMouseButton`, and `glfwGetTime`.
   - `ImGuiKeys.install()` chains `GLFW.glfwSetCharCallback` and forwards every codepoint to the previous callback (`before.invoke(window, codepoint)`).
4. **First-Person Camera Cursor Lock / Unlock (`viewpoint.FP.cursorMode()`):**
   - Viewpoint frees the FP mouse cursor when any of these are active: `SettingsWindow.shown()`, `DownloadAsk.shown()`, `BuildDriver.freeCursor()`, `InventoryScreen.freeCursor()`, or `GamePopups.freeCursor()`.
   - `viewpoint.interact.GamePopups.popup(KahluaTable)` checks `UIManager.getUI()` for Lua elements whose `Type` is in `GamePopups.TYPES` (includes `ISModalDialog`, `ISLiteratureUI`, `ISWorldMap`, `ISTradingUI`, `ISBaseEntityWindow`, etc.).

### 3.3 DeadCountyNights & ArcFrame (`Viewpoint_ArcB580_017`)
- **`DeadCountyNights.jar`** (SHA-256 `4c82f310bb74c3b6a47a8f20dcaceed0f423512189842c41ac53697e5b8f6456`): Uses **zero** ImGui. `FrameGenOverlayLogic` hooks Viewpoint's `AfterHudless` pass (before UI/HUD) and explicitly saves/restores VAO, program, sampler, texture, FBO, and viewport.
- **`ArcFrame` (`Viewpoint_ArcB580_017`):** Uses **zero** ImGui and does not patch `Display.update` UI presentation; its GL memory barriers protect Viewpoint 3D compute/SSBO/shadow/framegen passes on Intel Arc B580.

### 3.4 Coexistence Strategy for KnoxQuest (Contract)
- **Own Isolated Context:** Create KnoxQuest's own `ImGuiContext` + `ImGuiImplGl3("#version 130")` on the RenderThread (never `ImGuiImplGlfw`).
- **Strict Save/Restore:** On every frame where KnoxQuest UI is visible, save/restore `ImGui.getCurrentContext()`, `GL_DRAW_FRAMEBUFFER_BINDING` (bind FBO `0` while drawing), and defensively preserve viewport/scissor/program state; always call `ImGui.freeDrawData(drawData)`.
- **Hook Point:** Patch `org.lwjglx.opengl.Display.update()` `@OnEnter` (RenderThread, same stage as Viewpoint's `SettingsWindow.render()`). **UNVERIFIED (runtime):** Exact patch ordering relative to Viewpoint's `FrameGenPass.presenting()` when Frame Generation is enabled on Intel Arc B580 / GTX 1060 6GB — must be live-tested in Phase 1.
- **GLFW Text Input:** Chain `GLFW.glfwSetCharCallback` and always invoke the previous callback so Viewpoint and PZ never lose text input.
- **Viewpoint Cursor Unlock & Input Blocking:** While KnoxQuest is open, either host a lightweight Lua modal anchor recognized by PZ/Viewpoint (`UIManager` modal) or explicitly gate `MouseStateCache` / `KeyboardState` + Viewpoint cursor mode so FP camera look unlocks cleanly and restores prior state on close. **UNVERIFIED (runtime):** Exact interaction with Viewpoint `FP.cursorMode()` and `ProjectViewpointQOL` auto-relock — must be live-tested in Phase 1.

---

## 4. Verified B42.23.0 Java & Lua Hook Targets

### 4.1 Textures & World Map (Verified via `javap`)
- `zombie.core.textures.Texture`:
  - `public static Texture getSharedTexture(String)`
  - `public int getID()` (OpenGL texture ID usable in `ImDrawList.addImage`)
  - `public int getWidth()`, `public int getHeight()`, `public int getWidthHW()`, `public int getHeightHW()`
- `zombie.worldMap.WorldMapVisited`:
  - `public static WorldMapVisited getInstance()`
  - `public void setKnownInSquares(int, int, int, int)`
  - `public void setVisitedInSquares(int, int, int, int)`
  - `public void setKnownInCells(int, int, int, int)`
  - `public boolean isKnown(int, int)`, `public boolean isVisited(int, int)`
- `zombie.worldMap.symbols.WorldMapSymbolsV2`:
  - `addTranslatedText(String, UIFont, float, float)` / `addTranslatedText(String, String, float, float)`
  - `addUntranslatedText(String, UIFont, float, float)` / `addUntranslatedText(String, String, float, float)`
  - `addTexture(String, float, float)`
  - `removeSymbol(WorldMapBaseSymbolV2)`, `sendRemoveSymbol(WorldMapBaseSymbolV2)`

### 4.2 Gameplay & Progression Targets (Verified via `javap` & B42 `media/lua/`)
- **Kills:** Lua event `OnZombieDead` (verified in `LuaEventManager`).
- **XP / Skills:** Lua event `AddXP` (verified in `LuaEventManager`); Java `zombie.characters.IsoGameCharacter$XP`: `AddXP(PerkFactory$Perk, float, ...)`, `getXP(PerkFactory$Perk)`, `setXPToLevel(PerkFactory$Perk, int)`.
- **Inventory (on-demand / submit only — NO `OnPlayerUpdate` scan):** `zombie.inventory.ItemContainer`: `DoAddItem(InventoryItem)`, `getAllType(String)`, `getAllTypeRecurse(String)`, `getItems()`. Lua events `OnContainerUpdate`, `OnRefreshInventoryWindowContainers`.
- **Fluids (B42 ECS):** `zombie.entity.components.fluids.FluidContainer`: `getAmount()`, `getCapacity()`, `getPrimaryFluid()`, `getPrimaryFluidAmount()`, `contains(Fluid)`, `isEmpty()`, `isFull()`, `addFluid(...)`, `removeFluid(...)`.
- **Crafting & Building:**
  - Java: `zombie.entity.components.crafting.recipe.CraftRecipeManager`, `CraftRecipeData`, `CraftRecipe`.
  - Lua timed actions verified in `<PZ_INSTALL_DIR>/media/lua/shared/TimedActions/`: `ISCraftAction.lua` (plus B42 entity handcraft/build actions — **UNVERIFIED (runtime):** exact B42.23.0 completion callback names for Handcraft/Build UI vs legacy `ISCraftAction`; verify in Phase 2).
- **Animals (B42):** `zombie.characters.animals.IsoAnimal`: `killed(IsoPlayer)`, `getAnimalType()`, `getFullName()`, `petAnimal(IsoPlayer)`, `feedFromHand(IsoPlayer, InventoryItem)`, `milkAnimal(IsoGameCharacter, InventoryItem)`, `shearAnimal(IsoGameCharacter, InventoryItem)`, `getHook()`; Lua `media/lua/shared/Definitions/animal/ButcheringUtil.lua`.
- **Generator Repair:** Java `zombie.iso.objects.IsoGenerator` (`getCondition()`, `setCondition(int)`, `getFuel()`, `setFuel(float)`, `isActivated()`, `isConnected()`); Lua `media/lua/shared/TimedActions/ISFixGenerator.lua`.
- **Eat / Read / Heal:** Verified in `<PZ_INSTALL_DIR>/media/lua/shared/TimedActions/`: `ISEatFoodAction.lua`, `ISReadABook.lua`, `ISApplyBandage.lua`, `ISDisinfect.lua`, `ISStitch.lua`.
- **Fishing / Farming / Harvest:** Verified in `<PZ_INSTALL_DIR>/media/lua/shared/`:
  - `Farming/TimedActions/ISSeedActionNew.lua`, `ISWaterPlantAction.lua`, `ISHarvestPlantAction.lua`
  - `Fishing/FishingRod.lua`, `FishingUtils.lua` (**UNVERIFIED (runtime):** exact fish-caught server event hook in B42.23.0; verify in Phase 2).
- **Vehicles / Driving:** Java `zombie.vehicles.BaseVehicle`: `enter(int, IsoGameCharacter)`, `exit(IsoGameCharacter)`, `getDriver()`, `getCurrentSpeedKmHour()`, `getScriptName()`; Lua event `OnEnterVehicle`.
- **Multiplayer Transport:** Lua events `OnClientCommand`, `OnServerCommand` (verified in `LuaEventManager`).
