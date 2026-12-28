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
- **Lua global removal in ZombieBuddy 2.3.4 [OFFLINE-VERIFIED]:** Keep `@Exposer.LuaClass` on `KnoxQuestBridge` with the default empty `name`. `Exposer.exposeClassNow(Ljava/lang/Class;)V` takes the blank-name path at offsets 25–57 and leaves the simple name in the Lua environment.
  - [OFFLINE-VERIFIED] With `name = "KnoxQuestBridge"`, offset 72 logs `Exposing class to Lua: KnoxQuestBridge as KnoxQuestBridge` before registration at 110. The check at 113–124 requires a suffix of `"." + simpleName`. A bare name fails that check. The rename copies the table onto the same key at 141–146 and clears it with `rawset(simpleName, null)` at 151–156. `KahluaTableImpl.rawset` calls `Map.remove` at 101. The client tick then returns before `request_sync`.
  - [OFFLINE-VERIFIED] `OfflineWeaveSmokeTest` runs `PatchEngine.applyPatches`, creates a fresh game Kahlua environment and calls `Exposer.afterExposeAll()`. The old JAR lost the global. The corrected JAR retained `KnoxQuestBridge` and three `JavaFunction` entries: `pollIntent`, `receive` and `isOverlayOpen`.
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

### 3.3 Sibling Mod Conflict Audit (`DeadCountyNights`, `ArcFrame`, third-party camera fix, `CleanUI`) `[OFFLINE-VERIFIED]`
- **`DeadCountyNights.jar`** (SHA-256 `4c82f310bb74c3b6a47a8f20dcaceed0f423512189842c41ac53697e5b8f6456`): Uses **zero** ImGui and zero `Display.update`/`Mouse`/`KeyboardState` patches. `FrameGenOverlayLogic` hooks Viewpoint's `AfterHudless` pass (before UI/HUD) and explicitly saves/restores VAO, program, sampler, texture, FBO, and viewport.
- **`ArcFrame` (`Viewpoint_ArcB580_017`):** Uses **zero** ImGui and zero input/`Display.update` UI patches; its GL memory barriers protect Viewpoint 3D compute/SSBO/shadow/framegen passes on Intel Arc B580.
- **Third-party camera fix mod:** Uses **zero** ImGui and zero `Display.update`/`Mouse`/`KeyboardState` patches (camera clearance/FOV/hair/near-AO only).
- **`CleanUI` (Workshop `3437629766`):** Pure Lua UI skin (`0` `.jar` files); zero Java/ByteBuddy conflict with KnoxQuest.

### 3.4 Coexistence Implementation in Phase 1 (`[OFFLINE-VERIFIED]` static/weave; `[UNVERIFIED]` runtime)
- **Own Isolated Context:** `KnoxQuestOverlay` owns a private `ImGuiContext` + `ImGuiImplGl3("#version 130")` on the RenderThread (never `ImGuiImplGlfw`), skips cleanly if `Core.isImGui()` is `true`, and trips a fail-closed circuit breaker after `5` consecutive frame errors.
- **Strict Save/Restore:** Saves/restores `ImGui.getCurrentContext()` and `GL_DRAW_FRAMEBUFFER_BINDING` (`36006`) in `finally`, binds FBO `0` while drawing, and always calls `ImGui.freeDrawData(drawData)`.
- **Hook Point & FrameGen Ordering:** `Patch_DisplayUpdate` hooks `org.lwjglx.opengl.Display.update(boolean)` (`@OnEnter` with `@Patch.Argument(0) boolean processMessages`, `strictMatch = true`, non-recursive). `[UNVERIFIED]` Exact live ordering relative to Viewpoint's `FrameGenPass.presenting()` under Frame Generation on Intel Arc B580 / GTX 1060 6GB must be live-tested in Phase 1.
- **GLFW Chaining & Input Swallow:** Chains both `GLFW.glfwSetCharCallback` and `GLFW.glfwSetScrollCallback` (forwarding to previous callbacks whenever overlay is closed). While open, `Patch_MouseUpdate` (`Mouse.update` `@OnExit`) zeroes `Mouse.buttonDownStates` + `Mouse.wheelDelta`, and `Patch_KeyboardState` (`KeyboardState.isKeyDown(int)` `@OnExit`) returns `false`.
- **Viewpoint Cursor Unlock:** `mod/42/media/lua/client/KnoxQuest_Bridge.lua` polls `KnoxQuestBridge.isOverlayOpen()` on `Events.OnTick` (zero inventory scans) and adds/removes a transparent 1x1 `ISPanel` with `Type = "ISLiteratureUI"` (verified member of `viewpoint.interact.GamePopups.TYPES`) to `UIManager`, triggering Viewpoint's native `GamePopups.freeCursor()` / `lookAgain()` without touching `Viewpoint.jar`. `[UNVERIFIED]` Live lock/relock feel with `ProjectViewpointQOL` requires live verification.

### 3.5 ADR-005: Phase 5.2 context and font isolation [OFFLINE-VERIFIED]

Live playtesting reported that Viewpoint Settings used KnoxQuest's condensed heading face [TESTER-CLAIM]. The B42.23.0 and Viewpoint JARs match the hashes in sections 5 and 3.2. JDK 25.0.5.1 `javap -p -c -s` and the installed ImGui DLL establish the following:

- [OFFLINE-VERIFIED] `ImGui.getCurrentContext()` and both `createContext` overloads return the same static Java `IMGUI_CONTEXT` wrapper. `getCurrentContext()` and the no-arg `createContext()` overwrite `ptr` at offset 6; the atlas overload does so at 10. `setCurrentContext(ImGuiContext)` passes only `ptr` to JNI at offsets 1–4. In Phase 5.1 `initHost` saved the wrapper, called `createContext()` and then restored the already overwritten wrapper. Viewpoint `ImGuiFrame.create()` stores that same wrapper at offset 3; `draw()` reads it at 37–40 and its own saved wrapper at 109–123. The renderers can end up drawing in the same native context even though they created separate contexts. Viewpoint does call `createContext()`; it does not adopt an existing native context by design.
- [OFFLINE-VERIFIED] `ImGuiImplGl3.init(String)` calls `createDeviceObjects()` at 27. That calls `updateFontsTexture()` at 132, which reads the current context's `ImGui.getIO().getFonts()` at 7–10, then writes that atlas's texture ID at 111. GL3 cannot recover from Java selecting the wrong native context. The no-arg JNI creation allocates a separate native-owned atlas for each context; the native test measures distinct atlas pointers. An externally owned atlas would still return the shared Java context wrapper.
- [OFFLINE-VERIFIED] KnoxQuest retains a private Java handle copied from the created native pointer. Init and drawing save the previous pointer by value; `finally` restores the pointer in the shared wrapper and binds the previous native context, including pointer zero. Font clearing, baking and GL3 initialization happen with KnoxQuest's context bound. No Viewpoint code or patch descriptors change. `scripts/build_java.ps1 -TestImGuiIsolation` runs the packaged host against a MockViewpoint using the B42 JNI and a hidden GL3 window. Both init orders fail with Phase 5.1 and pass with Phase 5.2. The test checks current context after init and drawing, stable distinct atlas/default-font pointers, and distinct valid GL texture IDs in both orders. It also passed against the installed font files.

[UNVERIFIED] In-game Viewpoint Settings clipping and FrameGen behavior still require a live retest.

---

## 4. Verified B42.23.0 Java & Lua Hook Targets

### 4.1 Textures, Items, Paths & World Map `[OFFLINE-VERIFIED]`
- `zombie.scripting.ScriptManager` & `zombie.scripting.objects.Item`:
  - `ScriptManager.instance.FindItem(String)` -> `Item.getNormalTexture()`, `Item.getIcon()`
- `zombie.core.textures.Texture` & `imgui.ImDrawList`:
  - `public static Texture getSharedTexture(String)`
  - `public int getID()`, `getWidth()`, `getHeight()`; `public float getXStart()`, `getYStart()`, `getXEnd()`, `getYEnd()`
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
  - [OFFLINE-VERIFIED] See section 6 for legacy, handcraft and construction completion paths.
- **Animals (B42):** `zombie.characters.animals.IsoAnimal`: `killed(IsoPlayer)`, `getAnimalType()`, `getFullName()`, `petAnimal(IsoPlayer)`, `feedFromHand(IsoPlayer, InventoryItem)`, `milkAnimal(IsoGameCharacter, InventoryItem)`, `shearAnimal(IsoGameCharacter, InventoryItem)`, `getHook()`; Lua `media/lua/shared/Definitions/animal/ButcheringUtil.lua`.
- **Generator Repair:** Java `zombie.iso.objects.IsoGenerator` (`getCondition()`, `setCondition(int)`, `getFuel()`, `setFuel(float)`, `isActivated()`, `isConnected()`); Lua `media/lua/shared/TimedActions/ISFixGenerator.lua`.
- **Eat / Read / Heal:** Verified in `<PZ_INSTALL_DIR>/media/lua/shared/TimedActions/`: `ISEatFoodAction.lua`, `ISReadABook.lua`, `ISApplyBandage.lua`, `ISDisinfect.lua`, `ISStitch.lua`.
- **Fishing / Farming / Harvest:** Verified in `<PZ_INSTALL_DIR>/media/lua/shared/`:
  - `Farming/TimedActions/ISSeedActionNew.lua`, `ISWaterPlantAction.lua`, `ISHarvestPlantAction.lua`
  - [OFFLINE-VERIFIED] See section 6 for the pickup transition after the rod and manager states.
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

## 6. Phase 3 server and transport audit [OFFLINE-VERIFIED]

Inputs: install-local `projectzomboid.jar` and `ZombieBuddy.jar` (hashes in sections 5 and 1), `media/lua/` from 42.23.0, JDK 25.0.5.1 `jar tf` and `javap -p -s -c -v`. Offsets below are bytecode offsets. Lua globals refer to `zombie.Lua.LuaManager$GlobalObject`.

### Mutations [OFFLINE-VERIFIED]

- `instanceItem(String): InventoryItem` followed by `Actions.addOrDropItem(character,item)` in `shared/ActionManager.lua:4-24` calls `ItemContainer.AddItem(InventoryItem): InventoryItem`, tests `getCapacityWeight()` against `getEffectiveCapacity(character)`, then either removes and calls `IsoGridSquare.AddWorldInventoryItem(InventoryItem,float,float,float)` or calls `sendAddItemToContainer(ItemContainer,InventoryItem): void`. See also `server/ClientCommands.lua:230`. For consumption retain the owning container, `Remove(InventoryItem): void`, then `sendRemoveItemFromContainer(ItemContainer,InventoryItem): void` (`shared/TimedActions/ISFixGenerator.lua:62-70`, `server/BuildingObjects/ISBuildUtil.lua:149`). Both globals dispatch to GameServer at 8 only on the server.
- `addXp(IsoPlayer,PerkFactory$Perk,float): void` allows multipliers. For fixed awards `shared/TimedActions/ISBarricadeAction.lua:161` calls `addXpNoMultiplier(IsoPlayer,PerkFactory$Perk,float): void`. This calls `GameServer.addXp(...,true)` at 18 or SP `XP.AddXP(perk,amount,true,false,false)` at 39. The server calls `XP.AddXP(Perk,float,boolean,boolean,boolean,boolean)` with `doXPBoost=false` at 52 and `updateXpChecker()` at 59. Vanilla caps and physical perk eligibility still apply. `NetworkPlayerManager.update()` calls `NetworkPlayerAI.syncXp()V` at 139 on the server stats interval; `PlayerXpPacket` saves/loads the XP object. Lua `SyncXp(IsoPlayer)` checks `GameClient.client` at 0 and is client-to-server only. There is no lowercase global `syncXp`.
- `GameEntity.getFluidContainer(): FluidContainer` is inherited by inventory items. Use `getPrimaryFluid(): Fluid`, `Fluid.getFluidTypeString(): String`, `isPureFluid(Fluid): boolean`, `getAmount(): float` and `removeFluid(float): void` (also `(FZ)` in `shared/FeedingTrough/TimedActions/ISAddWaterToTrough.lua:22`). `syncItemFields(IsoPlayer,InventoryItem): void` sends to the owner at 60. `SyncItemFieldsPacket` calls `FluidContainer.save` at 258 and `load` at 343.
- `media/scripts/generated/items/normal.txt:13366-13375` gives `WaterBottle` a 1.0 litre container with randomized water or carbonated water. `Fluid.Get(String): Fluid` resolves the registered type. `FluidContainer.Empty()V`, `canAddFluid(Fluid)Z` and `addFluid(Fluid,float)V` let the server prepare a specific fill before adding or dropping the new item.
- `ScriptManager.getCraftRecipe(String)` returns `zombie.scripting.entity.components.crafting.CraftRecipe`; `getRecipe(String)` covers legacy recipes. `IsoGameCharacter.learnRecipe(String): boolean` checks known recipes and updates the list (`server/XpSystem/XpUpdate.lua:282`). `CharacterTrait.get(ResourceLocation.of(id))`, `CharacterTraitDefinition.getCharacterTraitDefinition(trait)`, `getMutuallyExclusiveTraits()`, `player:getCharacterTraits():get(trait)` and `:add(trait)` are typed B42 APIs. See `shared/Foraging/forageSystem.lua:1718` and `server/XpSystem/XpUpdate.lua:203-216`. `sendSyncPlayerFields(IsoPlayer,byte): void` dispatches on the server at 8. `SyncPlayerFieldsPacket.PF_Recipes=1`, `PF_Traits=2`, `PF_AlreadyReadBook=4`. See `ISResearchRecipe.lua:85` and `ISReadABook.lua:373`.
- `shared/TimedActions/ISReadABook.lua:315-317` uses `WorldMapVisitedServer.getInstance():setKnownInSquares(player,x1,y1,x2,y2)` on server and `WorldMapVisited.getInstance():setKnownInSquares(x1,y1,x2,y2)` locally. Bounds are integers. `client/ISUI/Maps/ISWorldMap.lua:1500` exposes `ISWorldMap.ShowWorldMap(playerNum,centerX,centerY,zoom)` for navigation.

### Completion evidence [OFFLINE-VERIFIED]

- `shared/Entity/TimedActions/ISHandcraftAction.lua:195,216,225` calls `performRecipe()` from SP `perform()` and server `complete()`. `complete()` returns true even if the recipe failed. `HandcraftLogic.performCurrentRecipe()Z` calls `CraftRecipeData.perform` at 53. Only successful input consumption and output creation reach `PlayerCraftHistory.addCraftHistoryCraftedEvent(String)` at 78. The nested history entry is inaccessible to Lua on the dedicated server. See section 15. Legacy `shared/TimedActions/ISCraftAction.lua:92-116` hands actual products to `Actions.addOrDropItem` or a floor container.
- `client/BuildingObjects/TimedActions/ISBuildAction.lua:152,201-229` submits `createBuildAction`, returns early on MP clients and calls `item:create(...)` in SP. `zombie.core.BuildAction.perform()Z` emits `OnProcessAction("build",character,args)` at 74-89. `shared/ActionManager.lua:26` calls `args.item:create`. `server/BuildingObjects/ISBuildIsoEntity.lua:515-609` checks placement, runs `buildPanelLogic:performCurrentRecipe()`, then places tiles. `BuildLogic.performCurrentRecipe()Z` invokes `CraftRecipeData.perform` at 48. Barricading has its own `ISBarricadeAction:complete()` at 109.
- `FishingRod.lua`, `FishingUtils.lua` and `client/Fishing/FishingManager.lua:30` lead to `FishingStates.lua:296-306`. `shared/TimedActions/Fishing/TimedActions/ISPickupFishAction.lua:16-58` changes `fishInInv` once, adds `self.item` to inventory and syncs it. Server `serverStart` emulates `PickupFishUpdate` every 100 ms. `complete()` merely returns true. `fishing_FishSize` distinguishes fish from trash. `OnFishingActionMPUpdate` is a packet event, not proof of a catch.
- `client/TimedActions/ISInventoryTransferAction.lua:477-510` consumes `queueList[1].items` after a successful transaction. `zombie.core.Transaction` emits `OnProcessTransaction` for moveables and floor drops, not ordinary loot. Client item IDs need server-side ownership, type and replay checks.

### Transport, authority and files [OFFLINE-VERIFIED]

- `sendClientCommand(IsoPlayer,String,String,KahluaTable)` and `sendServerCommand(IsoPlayer,String,String,KahluaTable)` target `OnClientCommand(module,command,player,args)` and `OnServerCommand(module,command,args)`. `isAdmin()Z` checks the **client** connection at 0-15. On the server `player:getRole():getDefaults():contains("Admin")` tests the authenticated role: `Role.getDefaults()` compares `Roles.getDefaultForAdmin()` at 120-124 and adds `Admin` at 128. `IsoPlayer.getUsername(): String` supplies the persistence key.
- ZombieBuddy `Exposer.exposeAnnotatedClasses` checks exact package at 40-47 and registers at 121. `exposeClassNow` calls `exposeLikeJavaRecursively` at 110 for a named class. Use static string/boolean methods. No Java entrypoint on the dedicated server.
- `getActivatedMods(): List<String>` delegates to `ZomboidFileSystem.getModIDs()` at 3. `getModFileReader(String modId,String relative): BufferedReader` resolves version then common (52/59), UTF-8 (128); the boolean overload delegates. Pass `media/...`, without `42/`. `listFilesInModDirectory(String,String): ArrayList<String>` visits common and version (71/92); `listFilesInDirectoryAux` skips directories at 62-68 and returns basenames at 77. Deduplicate names. Pure Lua needs a pack directory hint for arbitrary folders. Java can enumerate `ChooseGameInfo.Mod.getVersionDir()` directly.

[UNVERIFIED] Test packet delivery, action registration, grants, persistence across a world save, XP limits and map discovery in SP and on a dedicated 42.23.0 server. Signatures and vanilla call sites alone do not prove live behavior.

### Phase 3 implementation checks [OFFLINE-VERIFIED]

- `KnoxQuestBridge.pollIntent(): String`, `receive(String,String): void`, `disconnect(): void` and `packFolders(): String` carry scalar values. A session owns two `ConcurrentLinkedQueue` instances. Lua drains up to 16 intents per tick. The render loop applies queued replies before the closed-overlay early return. A session change discards the old queues. No Kahlua object enters the snapshot. Java tests check immutable prior frames and partial claims.
- `ModData.getOrCreate(String): KahluaTable` holds `KnoxQuest_State`. In SP `IsoPlayer.updateUsername()` returns early for client/server at 3-12 and uses the character's name at 13-33. The save records the first username for each local player slot so a renamed replacement retains progress. MP always uses the sender's username.
- `GameServer` invokes `IngameState.update` at 4118. `IngameState.onTick()` emits `OnTick` at 0-11. Travel samples use a 2,000 ms time gate, a driver identity test, a six-second sample limit and a displacement bound. `EveryOneMinute`, `EveryDays`, `OnCreatePlayer` and `AddXP` recheck level, survival and stage conditions. `IsoZombie` emits `OnZombieDead` at 48-52; the server checks `getAttackedBy()` and ignores duplicate deaths.
- Server/SP hooks wrap the existing methods without replacing their mutations. `ISMilkAnimal:milk` and `ISShearAnimal:update` (server `animEvent`) consume animal resources before `complete()`; check milk/wool deltas. `ISFixGenerator:complete` changes condition at line 70. `ISReadABook:complete` can return true on `forceStopped`. Bandaging and stitching use `doIt` to distinguish application from removal. `ISInventoryTransferAction:checkQueueList` runs at 309 before `createItemTransaction` at 313. The server witnesses an item in a nearby source, then resolves the same ID and type in the sender's inventory and deduplicates it.
- B42 vanilla scripts: `recipes_carpentry.txt` declares `SawLogs`; `recipes_trapping.txt` declares `MakeWoodenBoxTrap` with `NeedToBeLearn = true`; `entity_carpentry_crate_lvl1.txt` declares `Wood_Crate_Lvl1`. The latter requires Woodwork 3. The sample skill task itself requires level 2.

## 7. Phase 4 membership and clock audit [OFFLINE-VERIFIED]

JDK 25.0.5.1 `jar tf` and `javap -p -s -c` on the install-local 42.23.0 JAR (section 5 hash; installed ZombieBuddy hash matches section 1), plus vanilla `media/lua/`:

- `zombie.iso.areas.SafeHouse.hasSafehouse(Ljava/lang/String;)Lzombie/iso/areas/SafeHouse;` tests `getPlayers()Ljava/util/ArrayList;` (usernames, offsets 27-34) **or** `getOwner()Ljava/lang/String;` (38-45). No match returns null at 53. `hasSafehouse(Lzombie/characters/IsoPlayer;)Lzombie/iso/areas/SafeHouse;` delegates with `getUsername()` at 1-4. `getSafeHouse(String)` compares **title** at 27-31, not membership. See `client/ISUI/UserPanel/ISUserPanelUI.lua:139` and `ISSafehouseUI.lua:187-190` for zero-based member iteration and separate owner handling.
- `zombie.Lua.LuaManager$GlobalObject.getOnlinePlayers()Ljava/util/List;` calls `GameServer.getPlayers()` at 6 on servers. `getPlayerFromUsername(String)` instead calls `GameClient` at 4. Use sender usernames and the server list, not the client lookup.
- `GlobalObject.getTimestampMs()J` calls `System.currentTimeMillis()J` at 0. `getTimestamp()J` divides that value by 1000 at 3-6, losing milliseconds. Neither is monotonic. `getGametimeTimestamp()J` uses the game calendar at 0-12. `server/Foraging/forageServer.lua:213,303` uses `getTimestampMs()` for elapsed time. Keep deadlines in real epoch milliseconds and clamp backward jumps against a persisted high-water mark.
- Rechecked `shared/ActionManager.lua:4-24`: `Actions.addOrDropItem` handles overflow and already calls `sendAddItemToContainer` for retained items. Do not send a second add. See section 6 for the exact mutation APIs.
- `se.krka.kahlua.j2se.KahluaTableImpl.save(ByteBuffer)` calls `canSave(Object,Object): boolean` at 28. The harness checks that predicate and rebuilds nested values via `KahluaTableIterator.advance()Z`, `getKey()` and `getValue()`. This checks field types and loss of table identity without invoking the game's disk save path.

[UNVERIFIED] Native dedicated-server exposure, save/restart, offline invite delivery and two simultaneous clients still need live acceptance.

### Companion task evidence [OFFLINE-VERIFIED]

- `zombie.characters.IsoZombie.isCrawling()Z` and `zombie.GameTime.getTimeOfDay()F` exist in the installation JAR. `server/Farming/SFarmingSystem.lua:88` reads `getGameTime():getTimeOfDay()`. Count events inside the specified game-hour window, including windows across midnight. For driver arrival, use the existing bounded movement sample and the destination radius.
- `shared/Farming/TimedActions/ISPlowAction.lua:109-129` replaces the plant at `gridSquare`. `ISFertilizeAction.lua:59-76` and `ISCurePlantAction.lua:56-80` can return true without changing a plant. Compare values on the server object before and after the action. See `server/Farming/SPlantGlobalObject.lua:436-497,521-574` for `mildewLvl`, `fliesLvl`, `aphidLvl`, `slugsLvl`, `fertilizer` and `compost`.
- `IsoCompost` sets the container type to `composter` at 47-49 and the parent at 57. `ItemContainer.getParent()Lzombie/iso/IsoObject;`, `getSourceGrid()Lzombie/iso/IsoGridSquare;`, `getItemById(J)Lzombie/inventory/InventoryItem;` and `IsoObject.getContainer()Lzombie/inventory/ItemContainer;` support verifying the reverse transfer. The server requires prior ownership, the same full type and ID in a nearby `IsoCompost`, and absence from the player's inventory. The Kahlua test checks replay and a second deposit of the same item.
- `IsoZombie.onKilled` passes only the zombie to `OnZombieDead` at 48-52. `OnHitZombie` at `IsoZombie.Hit` offsets 75-83 carries a weapon before the hit resolves. `network.fields.hit.Bite.process` sets the attacker at 11; this alone cannot distinguish consecutive hits by the same zombie. [UNVERIFIED] A no-hit streak and attribution of the killing blow to a specific weapon need further server evidence. Do not count ordinary kills as proof of those conditions.

## Editor reads [OFFLINE-VERIFIED]

Phase 5 extends the Phase 2.6 mouse queue to button 1 for the editor context menu. The render thread binds the isolated context before dispatching editor shortcuts that access the clipboard. The four advice targets are unchanged.

JDK 25.0.5.1 `jar tf` and `javap -s -c` on the same local game JAR as section 5: `ScriptManager.getAllItems()Ljava/util/ArrayList;` calls `ScriptBucketCollection.getAllScripts` at offset 4. `Item.getFullName()Ljava/lang/String;` reads `moduleDotType` at 1. `Item.getDisplayName()` returns the display text. `PerkFactory.PerkList` contains `Perk` objects with `getId()` and `getParent()`. The editor reads these on demand from the Lua polling thread. The existing texture cache resolves sprites and atlas bounds on the render thread.

`IsoPlayer.getInstance()` supplies the local player. The inherited `getX()F`, `getY()F`, `getZ()F` values are cast to integers. `ItemContainer.getItems()` returns an `ArrayList`; `InventoryItem.getFullType()` returns the module-qualified ID. Inspect nested `InventoryContainer.getInventory()` once per container per import. [UNVERIFIED] Confirm display names, live item textures and player coordinates in game.

## 8. Book pause and notifications [OFFLINE-VERIFIED]

`GameWindow` checks `GameTime.isGamePaused()Z` at 406. The paused branch skips `GameStateMachine.update()V` at 491 and emits `OnTickEvenPaused` at 506–513 in game. Use this event to drain SP intents while the book owns the pause. Kahlua tests verify an intent during a book pause, restoration of speed 3, an existing pause and zero speed access on client or server MP paths.

JDK 25.0.5.1 `jar tf` and `javap -p -s -c` on the same install-local JAR as section 5: `UIManager.setSpeedControls(Lzombie/ui/SpeedControls;)V` replaces the control at offset 1. `LuaManager$GlobalObject.getGameSpeed()I` reads the control's speed at offset 9 and returns zero without a control. `setGameSpeed(I)V` checks the control at 9 and calls `SpeedControls.SetCurrentGameSpeed(I)V` at 29. Vanilla `client/SurvivalGuide/SurvivalGuide.lua:107` uses zero for pause. `IngameState` emits `OnTickEvenPaused` at 56–67. `ChatManager.showInfoMessage(String,String)` checks `sayChat` at 1–7, creates a local message at 13, sets its author at 19 and displays it at 27. [UNVERIFIED] Chat visibility depends on the active game UI. No live pause or chat session was recorded.

## 9. Phase 5.2 reward receipts and crate sources [OFFLINE-VERIFIED]

- [OFFLINE-VERIFIED] `Translator.tryFillMapFromFile` builds `media/lua/shared/Translate/<locale>/<category>.json` at offset 4 and reads UTF-8 at 44. B42's EN and RU `ItemName.json` use the full `Module.Item` key. `Item` assigns its display name through `Translator.getItemNameFromFullType(String)` at offsets 234–242 in the script finalization path. Without a translation or script `DisplayName`, `Item.getDisplayName()` returns the full name at 10–14. KnoxQuest had neither entry. The B42 loader resolves the new JSON name in both locales. `InventoryItem.save` writes a name only when it differs from `originalName` (358–393); `load` starts from the original name at 21–26, so existing unrenamed crates use the new stock name after loading.
- [OFFLINE-VERIFIED] `ISInventoryPaneContextMenu.lua:935` fires `OnFillInventoryObjectContextMenu` for player and loot panes. The old callback required `isInCharacterInventory(player)` and appended the option. A floor crate fails that predicate. World clicks also had no listener. `ISWorldObjectContextMenu.lua:213` fires `OnFillWorldObjectContextMenu`; `ISContextMenu.lua:914` defines `addOptionOnTop`. Both KnoxQuest entry points insert at the top. For carried bags the existing server `ItemContainer.getItemById(J)` already recurses at 77–83.
- [OFFLINE-VERIFIED] External crate intents carry an item ID and square coordinates. The server independently checks the saved owner and origin, square range, `IsoGridSquare.canReachTo`, `SafeHouse.isSafehouseAllowLoot` and container locks. Vanilla uses these reach and lock checks in `server/ISObjectClickHandler.lua:252–267`. For dropped crates, `IsoGridSquare.transmitRemoveItemFromSquare(IsoObject,Z)` calls `GameServer.RemoveItemFromMap` at 121 or `RemoveTileObject` at 128 in SP. The server removes the record before the item and checks removal before paying. Kahlua covers bag, floor, adjacent cabinet, foreign and stale IDs, blocked access, and replay after reopening the Phase 5.1 record in the new guide.
- [OFFLINE-VERIFIED] The server sends `reward_delivered` only to the recipient after measuring items that reached the inventory or floor. The Lua and Java bridges forward scalar `data` packets. The renderer combines the counts and resolves names through `zombie.scripting.objects.Item.getDisplayName()` without requiring a ready icon texture. Native EN/RU captures show the receipt with the quest window open and closed.

[UNVERIFIED] Interaction with third-party menu organizers and native MP inventory replication still need a live test.

## 10. Phase 5.3 dedicated co-op and input [OFFLINE-VERIFIED]

Rechecked the installation JARs against the SHA-256 values in sections 1 and 5 with JDK 25.0.5.1 `javap -p -s -c` and `-constants`.

- [OFFLINE-VERIFIED] `LuaManager$GlobalObject.getOnlinePlayers()Ljava/util/List;` tests `GameServer.server` at 0 and calls `GameServer.getPlayers()` at 6. Vanilla `server/XpSystem/XpUpdate.lua:297–300` and `server/Foraging/forageServer.lua:476–479` iterate `0..size()-1`. `sendServerCommand(IsoPlayer,String,String,KahluaTable)V` tests the same flag at 0 and calls `GameServer.sendServerCommand` at 10. The simulation dispatches through `OnClientCommand` with `isServer()` true and `isClient()` false. It uses the installation's Kahlua VM and mock players, clock and transport.
- [OFFLINE-VERIFIED] Use `SafeHouse.hasSafehouse(String)` for the authenticated sender. It checks the player list at 27–34 and the separate owner at 38–45. `getSafeHouse` accepts a square, title, bounds or integer, with no `IsoPlayer` overload. Only a team leader can invite, whether that leader owns the house or belongs to it.
- [OFFLINE-VERIFIED] `mod.info` has no `require=` dependency on ZombieBuddy. `javaJarFile` points to `media/java/client/`. When ZombieBuddy is present on a server, `JavaModInfo.validateAndCreate` checks this prefix at 78–83 and takes the skip path at 86. `ServerLuaTests` uses only `projectzomboid.jar` on its classpath.
- [OFFLINE-VERIFIED] The server stamps state deltas with the recipient's last snapshot number. The client queues up to 1,024 updates while that snapshot is incomplete, discards older generations and replays the matching updates after assembly. Kahlua tests interleave a claim and reset with reversed progress fragments. `o:0` carries online names, `i:<teamId>` carries pending invitations and `j:<teamId>` identifies the sender only on a fresh invitation.
- [OFFLINE-VERIFIED] `GameServer.getPlayers()Ljava/util/List;` allocates an `ArrayList` at 0 and fills it at 7. The targeted `GameServer.sendServerCommand` returns at 10 if the player has no address and at 41 if the connection is gone. It delegates to the connection overload at 47. Expiry sends one fresh snapshot per recipient after the reset batch. The simulation reorders a completion and a reset for the same quest, and checks private and team reservations after interrupted delivery.
- [OFFLINE-VERIFIED] `Core.isDoingTextEntry()Z` checks `Core.currentTextEntryBox` for null, `UITextEntryInterface.isEditable()` at 11 and `isDoingTextEntry()` at 24. The overlay checks the same predicates on a single reference. `client/Chat/ISChat.lua:617,625` focuses and unfocuses its text entry. The bundled GLFW constants are F9 298, K 75, J 74, F8 297 and Home 268. With Home assigned to the book, double-click still fits the chapter.

[UNVERIFIED] A live Linux server and two physical clients must confirm native packet delivery, inventory replication, save/restart, chat focus and interaction with other key bindings.

## 11. Phase 5.5 item inspection [OFFLINE-VERIFIED]

JDK 25.0.5.1 `jar tf` and `javap -p -s -c` on `<PZ_INSTALL_DIR>/projectzomboid.jar` (section 5 hash). The install-local ZombieBuddy hash matches section 1. Types below use Java notation. Collection getters have no arguments unless shown.

- [OFFLINE-VERIFIED] `zombie.scripting.ScriptManager.instance` exposes `FindItem(String)`, `FindItem(String,boolean)` and `getItem(String)` returning `zombie.scripting.objects.Item`. `getFullName()`, `getModuleName()` and `getDisplayName()` return `String`. `getItemsTag(zombie.scripting.objects.ItemTag): ArrayList<Item>` delegates to `getAllItemsWithTag` at 2. `ItemTag.getTranslationName(): String` reads its translation field. `zombie.entity.components.fluids.Fluid.Get(String): Fluid`, `getFluidTypeString(): String` and `getTranslatedName(): String` provide fluid IDs and names. `zombie.characters.skills.PerkFactory.Perks.FromString(String): Perk` and `Perk.getName(): String` resolve skills.
- [OFFLINE-VERIFIED] `getAllCraftRecipes(): ArrayList<CraftRecipe>` and `getAllRecipes(): ArrayList<Recipe>` each read their script bucket at 4. `getCraftRecipe(String)` and `getBuildableRecipe(String)` return `zombie.scripting.entity.components.crafting.CraftRecipe`. For an entity ID use `getGameEntityScript(String): zombie.scripting.entity.GameEntityScript`, `getComponentScriptFor(ComponentType.CraftRecipe)` and `CraftRecipeComponentScript.getCraftRecipe()`. `CraftRecipe.getName()` and `getTranslationName()` return strings. Loading calls `Translator.getRecipeName(String)` at 7 and stores the translation at 10. `client/PZAPI/ui/organisms/BuildUI.lua:290` falls back to `getName()`.
- [OFFLINE-VERIFIED] `getInputs(): ArrayList<InputScript>` and `getOutputs(): ArrayList<OutputScript>` use the same package as `CraftRecipe`. Both scripts expose `getResourceType(): zombie.entity.components.resources.ResourceType` (`Item`, `Fluid`, `Energy`, `Any`), `getAmount(): float`, `getMaxAmount(): float`, `getIntAmount(): int`, `isVariableAmount(): boolean` and `getOriginalLine(): String`. `InputScript.getItems(): List<String>` reads loaded IDs, `getPossibleInputItems(): List<Item>` reads `itemScriptCache` at 1, `getItemTags(): Set<ItemTag>` reads the tag set. `getPossibleInputFluids(): ArrayList<Fluid>`, `getInputFluidFilterDisplayName(): String`, `isKeep()`, `isDestroy()`, `isTool()` and `isItemCount()` describe alternatives and consumption (last four return boolean). See `client/Entity/ISUI/CraftRecipe/ISWidgetTooltipInput.lua:124,135`.
- [OFFLINE-VERIFIED] `OutputScript.getOutputMapper(): zombie.entity.components.crafting.recipe.OutputMapper`. `getPossibleResultItems(): ArrayList<Item>` calls that mapper's `getResultItems()` at 23. A missing mapper warns and returns an empty list. `getPossibleResultFluids(): ArrayList<Fluid>` and `getFluid(): Fluid` cover fluid outputs. `getItem(CraftRecipeData): Item` needs craft state. Possible results are alternatives; mapper conditions and `getChance(): float` can affect actual yields.
- [OFFLINE-VERIFIED] `CraftRecipe.getCategory(): String`, `getTags(): List<String>`, `getModTags(): List<String>`, `hasTag(CraftRecipeTag): boolean`, `isInHandCraftCraft()`, `isAnySurfaceCraft()`, `requiresSpecificWorkstation()` and `needToBeLearn()` (booleans). The workstation predicate rejects empty tags, in-hand, any-surface, entity and outdoor recipes at 9–49. `client/Entity/ISUI/CraftRecipe/ISCraftRecipeInfoBox.lua:52–55,73–74` checks surface and learning separately. Both recipe classes provide `getRequiredSkillCount(): int` and `getRequiredSkill(int)` returning the respective nested `RequiredSkill`, with `getPerk(): Perk` and `getLevel(): int`. Neither declares `getSkillRequired()`.
- [OFFLINE-VERIFIED] `getRecipe(String): zombie.scripting.objects.Recipe`. Legacy `Recipe.Load` translates the original name through `zombie.core.Translator.getRecipeName(String): String` at 2. `getOriginalname()`, `getName()` and `getNearItem()` return strings. `isRequiresWorkstation(): boolean`. `getSource(): ArrayList<Recipe.Source>` exposes `getItems(): ArrayList<String>`, `getCount(): float`, `getUse(): float`, `isKeep(): boolean`, `isDestroy(): boolean`. `getResult(): Recipe.Result` and `getResults(): ArrayList<Recipe.Result>` expose `getModule()`, `getType()`, `getFullType()` (strings) and `getCount(): int`.

### Distribution sources [OFFLINE-VERIFIED]

- [OFFLINE-VERIFIED] Under `media/lua/server/`, `Items/ProceduralDistributions.lua:1–31` defines `ProceduralDistributions.list[key] = {rolls=..., items={name,weight,...}, junk={rolls=...,items={...}}}`. Alternating arrays start at 1. Lines 23118–19 repeat `Nails` with weights 8 and 4; 15921 uses `Base.LouisvilleMap1`. Short names belong to `Base`; retain explicit module prefixes.
- [OFFLINE-VERIFIED] `Items/Distributions.lua:9–16,136–148,700,22712–15` inserts the same table at `Distributions[1]` and assigns `SuburbsDistributions`. Room/container entries use direct arrays, shared `ClutterTables` junk or `procedural=true` with `procList` records (`name`, `min`, `max`, optional `forceForTiles`, `weightChance`). A procedural reference selects a list, not an item weight. `Vehicles/VehicleDistributions.lua:1–25,47,86,11880–92` defines named containers, shared junk and `TruckBed` references, then inserts an aliased vehicle map at index 1. `zombie.inventory.ItemPickerJava` reads all three Lua globals (rawget offsets 12, 5 and 12 respectively for procedural, suburbs and vehicle tables).
- [OFFLINE-VERIFIED] `LuaManager.LoadDirBase()` loads shared and client at 6 and 12. `GameLoadingState` calls `LoadDirBase("server")` at 117 after both paths of the client test at 21–24. The single-argument overload supplies false; the two-argument method invokes `RunLua` at 496. `UIManager` fires `OnPreUIDraw` at 173 only for the default Lua thread. Menu preview cannot assume that server tables exist.
- [OFFLINE-VERIFIED] The ignored companion sample had 948 tasks across 34 chapters, all omitting `labelKey`. All 425 ITEM tasks specified `item`, 136 also listed `items`. Both task rows and node previews used the task type translation on omission in `67675e4`.
- [OFFLINE-VERIFIED] `getCraftRecipe` itself falls back to the entity bucket at 16–27 and extracts its component at 32–54. `InputScript` resolves `ItemTags.getItemsForTag` at 681 and fills the item cache at 753. Prefer this cache: a cold `getAllItemsWithTag` calls `getAllItems()` at 27. The legacy `isRequiresWorkstation()` returns false at 0–1 in this build. Deprecated `getNearItem()` reads `requiredNearObject` at 1.
- [OFFLINE-VERIFIED] The installed Kahlua VM loaded the three vanilla files plus their bag and clutter definitions. `TinOpener` matched `KitchenCannedFood` at weight 8, `Nails` matched `GarageCarpentry` at 12 and `Generator` matched `CrateGenerator` at 10 and several vehicles. A first synchronous lookup took 340 ms in one cold run. The client now processes at most 64 root entries per callback and checks a 4 ms budget between entries. Table discovery, individual entries and JVM pauses can exceed that target. A cold offline run used 89 calls with a 37 ms peak. Further lookups each took a single call.

[UNVERIFIED] Check availability and parity of distribution globals after real mod loading in SP and MP, first lookup cost and third-party recipe compatibility. Container weights are relative script weights, not world spawn probabilities.

## 12. Pass A: language, menu and atlas bounds [OFFLINE-VERIFIED]

- [OFFLINE-VERIFIED] JDK 25.0.5.1 `jar tf` and `javap -p -s -c` on `<PZ_INSTALL_DIR>/projectzomboid.jar` (42.23.0, SHA-256 `88987df1947615122ef2e565f16ea61ad8c090e32107efed7511416ca45e436f`). `zombie.core.Translator.getLanguage()Lzombie/core/Language;` reads the cached language at 0. When absent, it tries the Core option, the JVM locale and the default. Offsets 27, 51 and 63 write the static field. `zombie.core.Language.name()Ljava/lang/String;` reads `name` at 1 and returns at 4.
- [OFFLINE-VERIFIED] `GameWindow` calls `Mouse.update()V` at 117. The existing exit advice samples the language and whether `GameClient.client` is set or `IsoPlayer.getInstance()Lzombie/characters/IsoPlayer;` returns a player (static field at 0). One volatile reference publishes the booleans and code. Rendering uses that snapshot and the loaded dictionaries. No game language object crosses threads.
- [OFFLINE-VERIFIED] A standalone JVM probe supplied B42 `Language` objects for RU, EN, UA, DE, FR, ES, PTBR, PL, TR, CN, JP and KO. The packaged mouse handler and `AUTO` returned the requested code on all 24 calls with no player and the client flag alternately clear and set. The probe supplied the languages directly; the game did not load its settings.
- [OFFLINE-VERIFIED] On a ready `Texture`, `getWidth()I` and `getHeight()I` describe the sprite. `getWidthOrig()I` and `getHeightOrig()I` fall back to those dimensions at 8 if the original field is zero. `getOffsetX()F` and `getOffsetY()F` read separate padding offsets at 1. The four `getXStart`, `getYStart`, `getXEnd`, `getYEnd` methods return atlas UVs (`()F`). Fit the visible rectangle using the sprite aspect ratio and those UVs. Reapplying the original canvas offsets would shift trimmed art.
- [UNVERIFIED] Check startup and language changes in the live menu, SP and MP transitions, client texture readiness and an optional CJK font on both target GPUs.

## 13. User files on B42.23.0 [OFFLINE-VERIFIED]

- [OFFLINE-VERIFIED] JDK 25.0.5.1 `jar tf` and `javap -p -s -c -v` on the installation JAR (section 5 SHA-256). `LuaManager$GlobalObject.getFileReader(Ljava/lang/String;Z)Ljava/io/BufferedReader;` calls `LuaManager.legacyModStorage` at 6 and `ModStorage.reader` at 10. False returns null on absence. The nearest Lua frame supplies `ChunkOrigin.modId()` at 38. The game rejects a missing mod ID at 67. The call at 119 uses `ModStorage.forMod`. These methods have no SP/dedicated branch.
- [OFFLINE-VERIFIED] `forMod` lowercases the **mod ID** at 47. `ZomboidFileSystem.getModStorageDir(String)` uses `mod_storage` at 1. `existingFile(String)` tries that root at 19, renamed roots at 28 and `legacyFile` at 88. `reader` selects UTF-8 at 31. `listFilesInZomboidLuaDirectory(Ljava/lang/String;)Ljava/util/List;` delegates at 10 to `ModStorage.list`, which merges basenames from those roots (26–85). `validName` rejects traversal and absolute names, normalizes separators at 54 and preserves case.
- [OFFLINE-VERIFIED] `LuaManager.getLuaCacheDir()Ljava/lang/String;` calls `ZomboidFileSystem.instance.getCacheDir()` at 3 and concatenates the separator and literal `Lua` at 9 (bootstrap 5). Thus `getFileReader("KnoxQuest/packs/index.json", false)` reaches `<cache>/Lua/KnoxQuest/packs/index.json` **as a fallback**. On a case-sensitive filesystem keep `Lua`, `KnoxQuest`, `packs`, `lang` and uppercase language codes exactly as written. Keep `<cache>/mod_storage/knoxquest/KnoxQuest/packs` absent. Java reports a conflicting tree before reading or writing user packs.
- [UNVERIFIED] Actual Linux permissions, Lua chunk origins and file visibility in a running world require live acceptance.

## 14. Version 1.0.1 [OFFLINE-VERIFIED]

- [OFFLINE-VERIFIED] The installation hashes match sections 1 and 5. JDK 25.0.5.1 `javap` shows `KeyboardState.poll()` reading `org.lwjglx.input.Keyboard.isKeyDown(I)Z` at 103. `Keyboard.KEY_ESCAPE` is 1. `GameKeyboard.update` reads the cached state at 104 and can emit `OnKeyPressed` at 215–221 on release. The existing `KeyboardState.isKeyDown(I)Z` advice calls `KnoxQuestOverlay.shouldSwallowKey(IZ)Z`. The woven test covers a cached up sample, a held press, unrelated Return, release and the next press. The other three targets are unchanged.
- [OFFLINE-VERIFIED] For each recipient, `afterSnapshot` names the baseline and `deltaSeq` starts at 1 for subsequent changes. Lua handles `track_loot` separately. The bridge sends other numbered changes as `delta` with `sequence:command:data`. Java reorders up to 1,024 positions, discards replays and requests a snapshot on overflow or a persistent gap. An announced `p:<id>=1` must resolve to an indexed user directory before gameplay resumes.
- [OFFLINE-VERIFIED] Each snapshot sets `c.trackLoot` to the switch sent to that player. `installedRevision()` returns `-1` until the RenderThread accepts the latest snapshot's catalog, even at revision zero. Block direct Lua commands except `request_sync`. Discard pending gameplay commands across snapshots. Keep local operations, `request_sync` and the SP `editor_reload` handshake. Retry the inventory check while the book is open.
- [OFFLINE-VERIFIED] `loot_source` and `loot` accept up to 20 IDs per `itemIds` array. The server permits 128 source IDs and 128 confirmation IDs per player per second, 128 pending IDs and 64 total commands per second. Excess requests are dropped. Check age per item (60 seconds), revision, actor, location, ownership, type and prior credit. Kahlua moved four groups of 20 in eight commands each for LOOT and COMPOST. The server records verified outbound items even before LOOT unlocks.
- [OFFLINE-VERIFIED] `ISBuildIsoEntity.setInfo` runs the barricade creation callback. Count a change in barricade strength. Check plant increases across `SFarmingSystemCommands.water` and completion, and deduplicate `ISPetAnimal.animEvent` and completion per action. Both ground and hook butchering require yield. For an overflow generator, `IsoGridSquare.AddWorldInventoryItem` tests the full type and tag at 23–50 and creates `IsoGenerator` at 53–68. Confirm a new special object with matching `generatorFullType` for the receipt.
- [OFFLINE-VERIFIED] `OutputMapper.getEntrees()Ljava/util/ArrayList;` supplies `OutputEntree.result` and `pattern`. Match distinct participating inputs and keep repeated results. Read `InputScript.getAmount(String)`, `getMaxAmount(String)` and `isUsesPartialItem(Item)` for alternatives. `getConsumeFromItemScript()` and `getCreateToItemScript()` supply attached resources. An `isAcceptsAnyItem()` input gated by `CraftRecipe.LuaCall.OnTest` is conditional. The index never calls the Lua predicate. Tests use B42 objects with sample data, including two independent 209-rule maps and 796 repetitions of a synthetic recipe.
- [OFFLINE-VERIFIED] Index explicit mapper patterns first. Use the remaining search budget (16,384 steps per recipe, depth 64) for multi-input defaults. Only combine slots belonging to the same mapper. Very large declarations can omit fallback combinations beyond that budget.
- [OFFLINE-VERIFIED] A loot row uses `source|room:bin` with additional references separated by `|`. Keep each weight once. `Floor:Generator` carries zero and has no weight bar. `IsoCell.ProcessSpottedRooms()V` tests `shed`, `garage`, `garagestorage`, `storageunit` and `farmstorage` at 73–149 before the sandbox check and random placement. These rooms describe eligibility only.
- [UNVERIFIED] Confirm live packet timing, simultaneous transfers, action wrapper order, Viewpoint input, game saves, the full modded registry and script-thread costs before deployment.

## 15. Version 1.0.2

- [LIVE-VERIFIED] The supplied 2026-12-28 dedicated server log excerpt reports `attempted index: getCraftCount of non-table` on `PlayerCraftHistory$CraftHistoryEntry` at `KnoxQuest_Trackers.lua:283`, from `ISHandcraftAction.complete:216`. The object existed. The tracker failed while looking up its method. Only the original failure has live evidence.
- [OFFLINE-VERIFIED] `PlayerCraftHistory$CraftHistoryEntry` declares private `craftCount:I` and `lastCraftTime:D` and public `getCraftCount()I` and `getLastCraftTime()D`. Neither the entry nor its getters carry `@UsedFromLua`. `LuaManager$Exposer.exposeAll()` registers the outer class at 910–913. After building the allowlist, `shouldExpose` returned false for the entry and true for `HandcraftLogic` and `CraftRecipeData`. Full offline game initialization stopped during sandbox setup. Kahlua reproduced the logged lookup failure on a real Java entry.
- [OFFLINE-VERIFIED] Inside `ISHandcraftAction:performRecipe` the tracker briefly wraps `logic`. It restores the original receiver before invoking `HandcraftLogic.performCurrentRecipe()Z` once and records its boolean result. The call at 53 returns `CraftRecipeData.perform` at 56. This covers SP line 196 and server line 216 even for a successful recipe without an item output. `CraftRecipeData.getAllCreatedItems()Ljava/util/ArrayList;` collects applied item outputs at 41–43 in the list overload. Match the set once per successful action. Legacy floor deliveries compare identities. `ISBuildIsoEntity:create` checks for new objects or increased barricade strength across `setInfo` calls and records one placement.
- [OFFLINE-VERIFIED] `CraftRecipeData.perform` returns false at 17–18 or 83–84. Success records the craft at 78 and returns true at 81–82. With the packaged server tracker, vanilla action and B42 Java logic, tracker progress and the Java history count both reached 1, 2, 3 and 4 across alternating server and SP branches. Clearing the Java recipe left both counts at 4 even though `complete()` returned true twice. This isolated test used an in-memory player, four explicit B42 class registrations and a recipe without items. Separate Kahlua fixtures supplied multiple outputs.
- [OFFLINE-VERIFIED] The server derives `claim_chapter` membership from the enclosing chapter and the quest named by the existing `questId` bridge field. It shares the 150 ms `claim_all` limit across one-second request windows, checks the catalog revision and uses `S.claim` without a choice. Kahlua covered two chapters, invalid IDs, forged arguments, stale revisions, replay and optional rewards.
- [OFFLINE-VERIFIED] Installation hashes match sections 1 and 5. JDK 25.0.5.1 `javap -p -s -c` shows that `Display.create` destroys the earlier GLFW window at offset 11, creates an unshared window at 198 and replaces `Display.capabilities` at 302. A changed handle or capabilities object triggers a new GL3 backend. Keep the private ImGui context, font atlas and three callback objects. Chain the replacement window's listeners once and discard stale input and texture IDs. Calling `ImGuiImplGl3.dispose()` on the old backend in the new context would delete unrelated GL names (`glDeleteBuffers` at 4 and 11).
- [OFFLINE-VERIFIED] The hidden-window test changed GL contexts, checked mouse, character and wheel forwarding with the book open and closed, then drew a frame and checked the foreign ImGui pointer. A separate preferences file supplied 125% scale before the first frame. `GLFW.glfwSetClipboardString(long,CharSequence)` calls `MemoryStack.nUTF8` at 13. Check the ASCII code length and available stack before that call.
- [OFFLINE-VERIFIED] The game thread replaces the item and recipe lookup on a game language change or a refresh request. The renderer clears cached texture names and refreshes the editor catalog. The Lua distribution index remains available. `Item.getDisplayName()` reads a field at 1, as does `CraftRecipe.getTranslationName()`. A book language override cannot supply translations missing from the game's current script objects.
- [UNVERIFIED] Retest the original crafting sequence, third-party action wrappers, active mod translations, window replacement and Viewpoint input in game. Offline results do not establish dedicated-server packet timing or live GL ownership.
