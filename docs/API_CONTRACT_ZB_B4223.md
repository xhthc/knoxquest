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

## 2. ZombieBuddy 2.3.4 `mod.info`, Package Discovery & Server-Skip Contract `[OFFLINE-VERIFIED]`

Verified via `javap -p -c me.zed_0xff.zombie_buddy.JavaModInfo`, `PatchEngine`, and real offline `PatchEngine.applyPatches("io.github.xhthc.knoxquest", cl)`:

- **Parsed keys (`parseModInfoFile`, case-insensitive prefix match, NO numeric suffixes):**
  - `javajarfile=`
  - `javapkgname=`
  - `zbversionmin=`
  - `zbversionmax=`
  - `javapreload=`
- **CRITICAL — Exact-Package Discovery Rule `[OFFLINE-VERIFIED]`:**
  - `PatchEngine.collectPatches(pkgName, cl)` and `@Exposer.LuaClass` ONLY register classes directly inside the exact `javaPkgName` package (`io.github.xhthc.knoxquest`) and **skip subpackages** (e.g. `.events`, `.runtime`).
  - Therefore all thin `@Patch` classes (`Patch_DisplayUpdate`, `Patch_MouseUpdate`, `Patch_KeyboardState`) and `@Exposer.LuaClass` (`KnoxQuestBridge`) MUST reside directly in `io.github.xhthc.knoxquest` and delegate into `ui/`, `runtime/`, and `core/`.
- **Patch Ordering & `strictMatch = true` Overload Trap `[OFFLINE-VERIFIED]` (runtime FrameGen order `[UNVERIFIED]`):**
  - `@Patch` has NO `priority` or `order` attribute (`className`, `methodName`, `isAdvice`, `warmUp`, `IKnowWhatIAmDoing`, `strictMatch`).
  - `PatchEngine.applyPatches` installs one `AgentBuilder.Default()` `ClassFileTransformer` per mod in mod-load order using ByteBuddy `Advice.to(patchClass).on(matcher)`.
  - **CRITICAL — ZombieBuddy `2.3.4` `strictMatch = true` Overload Trap (`PatchEngine$2.matches`):**
    - When `strictMatch = true` and the advice method takes 0 parameters (`val$noParam = true`, `val$maps.isEmpty() = true`), `PatchEngine$2` returns `true` ONLY for `paramCount == 0` and explicitly returns `false` for `paramCount > 0`!
    - In PZ `42.23.0`, `zombie.core.opengl.RenderThread` calls `org.lwjglx.opengl.Display.update(Z)V` (`Display.update(true)`) directly and NEVER calls the 0-arg `Display.update()V` wrapper. Therefore, a 0-arg `@Patch.OnEnter` with `strictMatch = true` silently weaves the dead `Display.update()V` method while skipping `Display.update(boolean)` (while ByteBuddy still reports `TRANSFORM org.lwjglx.opengl.Display`!).
    - `Patch_DisplayUpdate` therefore keeps `strictMatch = true` and explicitly declares `@Patch.Argument(0) boolean processMessages` to bind strictly to `Display.update(Z)V`. Because `Display.update(boolean)` is non-recursive (`swapBuffers()` -> `processMessages()`), no `displayUpdateDepth` counter or `@Patch.OnExit` is needed.
    - Verified via `javap`, live `DebugLog`, and ASM bytecode assertions in `OfflineWeaveSmokeTest`: `zombie.input.Mouse` has only one `update` method (`update()V`, called by `GameWindow`), and `zombie.input.KeyboardState` has only one `isKeyDown` method (`isKeyDown(I)Z`, called by `GameKeyboard`), so `Patch_MouseUpdate` and `Patch_KeyboardState` both match their real runtime signatures under `strictMatch = true`.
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

### 3.3 Sibling Mod Conflict Audit (`DeadCountyNights`, `ArcFrame`, `FPCameraFix`, `CleanUI`) `[OFFLINE-VERIFIED]`
- **`DeadCountyNights.jar`** (SHA-256 `4c82f310bb74c3b6a47a8f20dcaceed0f423512189842c41ac53697e5b8f6456`): Uses **zero** ImGui and zero `Display.update`/`Mouse`/`KeyboardState` patches. `FrameGenOverlayLogic` hooks Viewpoint's `AfterHudless` pass (before UI/HUD) and explicitly saves/restores VAO, program, sampler, texture, FBO, and viewport.
- **`ArcFrame` (`Viewpoint_ArcB580_017`):** Uses **zero** ImGui and zero input/`Display.update` UI patches; its GL memory barriers protect Viewpoint 3D compute/SSBO/shadow/framegen passes on Intel Arc B580.
- **`CoopPack_FPCameraFix_4223`:** Uses **zero** ImGui and zero `Display.update`/`Mouse`/`KeyboardState` patches (camera clearance/FOV/hair/near-AO only).
- **`CleanUI` (Workshop `3437629766`):** Pure Lua UI skin (`0` `.jar` files); zero Java/ByteBuddy conflict with KnoxQuest.

### 3.4 Coexistence Implementation in Phase 1 (`[OFFLINE-VERIFIED]` static/weave; `[UNVERIFIED]` runtime)
- **Own Isolated Context:** `KnoxQuestOverlay` owns a private `ImGuiContext` + `ImGuiImplGl3("#version 130")` on the RenderThread (never `ImGuiImplGlfw`), skips cleanly if `Core.isImGui()` is `true`, and trips a fail-closed circuit breaker after `5` consecutive frame errors.
- **Strict Save/Restore:** Saves/restores `ImGui.getCurrentContext()` and `GL_DRAW_FRAMEBUFFER_BINDING` (`36006`) in `finally`, binds FBO `0` while drawing, and always calls `ImGui.freeDrawData(drawData)`.
- **Hook Point & FrameGen Ordering:** `Patch_DisplayUpdate` hooks `org.lwjglx.opengl.Display.update(boolean)` (`@OnEnter` with `@Patch.Argument(0) boolean processMessages`, `strictMatch = true`, non-recursive). `[UNVERIFIED]` Exact live ordering relative to Viewpoint's `FrameGenPass.presenting()` under Frame Generation on Intel Arc B580 / GTX 1060 6GB must be live-tested in Phase 1.
- **GLFW Chaining & Input Swallow:** Chains both `GLFW.glfwSetCharCallback` and `GLFW.glfwSetScrollCallback` (forwarding to previous callbacks whenever overlay is closed). While open, `Patch_MouseUpdate` (`Mouse.update` `@OnExit`) zeroes `Mouse.buttonDownStates` + `Mouse.wheelDelta`, and `Patch_KeyboardState` (`KeyboardState.isKeyDown(int)` `@OnExit`) returns `false`.
- **Viewpoint Cursor Unlock:** `mod/42/media/lua/client/KnoxQuest_Bridge.lua` polls `KnoxQuestBridge.isOverlayOpen()` on `Events.OnTick` (zero inventory scans) and adds/removes a transparent 1x1 `ISPanel` with `Type = "ISLiteratureUI"` (verified member of `viewpoint.interact.GamePopups.TYPES`) to `UIManager`, triggering Viewpoint's native `GamePopups.freeCursor()` / `lookAgain()` without touching `Viewpoint.jar`. `[UNVERIFIED]` Live lock/relock feel with `ProjectViewpointQOL` requires live verification.

---

## 4. Verified B42.23.0 Java & Lua Hook Targets

### 4.1 Textures, Items, Paths & World Map `[OFFLINE-VERIFIED]`
- `zombie.scripting.ScriptManager` & `zombie.scripting.objects.Item`:
  - `ScriptManager.instance.FindItem(String)` -> `Item.getNormalTexture()`, `Item.getIcon()`
- `zombie.core.textures.Texture` & `imgui.ImDrawList`:
  - `public static Texture getSharedTexture(String)`
  - `public int getID()`, `getWidth()`, `getHeight()`, `getXStart()`, `getYStart()`, `getXEnd()`, `getYEnd()`
  - `ImDrawList.addImage(int texId, float pMinX, float pMinY, float pMaxX, float pMaxY, float uv0x, float uv0y, float uv1x, float uv1y, int col)` (takes `int` texture ID directly matching `Texture.getID()`, plus atlas UVs)
- `zombie.ZomboidFileSystem` & `zombie.core.Translator`:
  - `ZomboidFileSystem.instance.getModDir(String modId)` (with `CodeSource` parent walk fallback in `ModPathResolver`)
  - `Translator.getLanguage()` -> `Language.name()` (`"EN"`, `"RU"`, etc.)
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
  - [OFFLINE-VERIFIED] Legacy `media/lua/shared/TimedActions/ISCraftAction.lua` exists. [UNVERIFIED] Phase 3 must identify the B42.23.0 Handcraft/Build UI completion callback.
- **Animals (B42):** `zombie.characters.animals.IsoAnimal`: `killed(IsoPlayer)`, `getAnimalType()`, `getFullName()`, `petAnimal(IsoPlayer)`, `feedFromHand(IsoPlayer, InventoryItem)`, `milkAnimal(IsoGameCharacter, InventoryItem)`, `shearAnimal(IsoGameCharacter, InventoryItem)`, `getHook()`; Lua `media/lua/shared/Definitions/animal/ButcheringUtil.lua`.
- **Generator Repair:** Java `zombie.iso.objects.IsoGenerator` (`getCondition()`, `setCondition(int)`, `getFuel()`, `setFuel(float)`, `isActivated()`, `isConnected()`); Lua `media/lua/shared/TimedActions/ISFixGenerator.lua`.
- **Eat / Read / Heal:** Verified in `<PZ_INSTALL_DIR>/media/lua/shared/TimedActions/`: `ISEatFoodAction.lua`, `ISReadABook.lua`, `ISApplyBandage.lua`, `ISDisinfect.lua`, `ISStitch.lua`.
- **Fishing / Farming / Harvest:** Verified in `<PZ_INSTALL_DIR>/media/lua/shared/`:
  - `Farming/TimedActions/ISSeedActionNew.lua`, `ISWaterPlantAction.lua`, `ISHarvestPlantAction.lua`
  - [OFFLINE-VERIFIED] `Fishing/FishingRod.lua`, `FishingUtils.lua`. [UNVERIFIED] Phase 3 must verify the B42.23.0 fish-caught server event.
- **Vehicles / Driving:** Java `zombie.vehicles.BaseVehicle`: `enter(int, IsoGameCharacter)`, `exit(IsoGameCharacter)`, `getDriver()`, `getCurrentSpeedKmHour()`, `getScriptName()`; Lua event `OnEnterVehicle`.
- **Multiplayer Transport:** Lua events `OnClientCommand`, `OnServerCommand` (verified in `LuaEventManager`).

## 5. Phase 2 client-only MP cursor decision

### Vanilla caller audit [OFFLINE-VERIFIED]

Input: `<PZ_INSTALL_DIR>/projectzomboid.jar`, B42.23.0, SHA-256 `88987df1947615122ef2e565f16ea61ad8c090e32107efed7511416ca45e436f`. Used JDK 25.0.5.1 `jar` and `javap -p -s -c -v`. The install-local ZombieBuddy 2.3.4 hash matches section 1.

- Scanned 23,708 class files for `isModalVisible`. Four contained the symbol: `zombie.ui.UIManager`, `UIElementInterface`, `UIElement` and `AtomUI`. No `invokestatic zombie/ui/UIManager.isModalVisible:()Z` caller appeared in vanilla bytecode.
- `UIManager.isModalVisible()Z` enumerates `getUI()` at offsets 3 and 12. Offset 24 calls `UIElementInterface.isModalVisible()Z` via `invokeinterface`. Returns at 33 and 41. `UIElement` calls the instance method at offset 47 via `invokevirtual`. The interface and `AtomUI` declare instance methods. The patch targets only the static manager query.
- The only match in the vanilla Lua tree is `client/OptionScreens/MainScreen.lua:1612`. `MainScreen:onKeyRelease` exits when `self.inGame` at 1610 and filters Escape/Return at 1611. No direct in-game pause, HUD visibility or control path appeared in these callers. This audit cannot rule out reflection or other mods.

### Decision and safeguards [OFFLINE-VERIFIED]

Phase 1 identified Viewpoint's capture predicate as `!FP.cursorMode && !player.isDead() && !UIManager.isModalVisible() && !View.cursorHeld`. The Lua anchor remains available where client scripts run. `Patch_ModalVisible` supplies the missing signal for MP clients, including servers that omit the client Lua. Its exit advice preserves a true result and changes false only when the book is open, `GameClient.client:Z` is set, `IsoPlayer.getInstance()Lzombie/characters/IsoPlayer;` returns a player and Viewpoint is detected. Any exception preserves the original result. No UI collection writes or GLFW cursor mode changes. The SP path keeps the original query. The closed HUD issues foreground draw commands without ImGui windows or mouse polling.

The fourth `OfflineWeaveSmokeTest` ASM assertion requires `zombie/ui/UIManager.isModalVisible()Z` to invoke `KnoxQuestOverlay.needsModalCursor()Z`. The other three assertions still target `Display.update(Z)V`, `Mouse.update()V` and `KeyboardState.isKeyDown(I)Z`; `Display.update()V` stays untouched.

### Runtime checks [UNVERIFIED]

Test F9 and Esc in SP and MP with and without the Lua bridge. Check cursor release, camera recapture, hotbar input, menu keys, other modal dialogs and FrameGen ordering. No live evidence of MP capture, HUD coexistence, pause behavior or GPU cost was collected for Phase 2.

### Pack and HUD bindings [OFFLINE-VERIFIED]

`ZomboidFileSystem.getModIDs()Ljava/util/List;` returns the active list (`getfield mods` at offset 1). The client takes a copy at open/reload and compares exact IDs. `getCacheDir()Ljava/lang/String;` supplies the client preference root. `Texture.isReady()Z` and a positive ID gate icon caching. A failed lookup can retry after 750 ms. `Item.getDisplayName()Ljava/lang/String;` supplies tooltips for resolved items.

### Phase 2.6 input and scale [OFFLINE-VERIFIED]

The host chains `glfwSetMouseButtonCallback` alongside the existing character and scroll callbacks. Only presses on buttons 0, 3 and 4 enter the bounded queue while open. The callback forwards every event to the previous listener. Held state still comes from `glfwGetMouseButton`. `feedInput` divides window size and pointer coordinates by the same `uiScale` and multiplies the framebuffer ratio by it. The GL3 backend reads `ImDrawData.getFramebufferScale` at bytecode offset 29. Native captures tested 85%, 100%, 115% and 125% with the game closed. Search, chapter text entry and ImGui text input suppress keyboard panning.

[UNVERIFIED] Check the callback chain with other mods in SP and MP. The offline fixture cannot establish live cursor ownership or FrameGen order.
