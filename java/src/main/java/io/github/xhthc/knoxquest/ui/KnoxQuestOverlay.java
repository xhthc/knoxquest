package io.github.xhthc.knoxquest.ui;

import imgui.ImFont;
import imgui.ImFontAtlas;
import imgui.ImFontConfig;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.gl3.ImGuiImplGl3;
import imgui.internal.ImGuiContext;
import io.github.xhthc.knoxquest.core.QuestModel.RenderSnapshot;
import io.github.xhthc.knoxquest.core.QuestModel.FontFiles;
import io.github.xhthc.knoxquest.core.QuestModel.ThemeData;
import io.github.xhthc.knoxquest.core.ClientPrefs;
import io.github.xhthc.knoxquest.core.LiveProgressStore;
import io.github.xhthc.knoxquest.core.Navigation;
import io.github.xhthc.knoxquest.runtime.ItemLookup;
import io.github.xhthc.knoxquest.runtime.ItemTextureCache;
import io.github.xhthc.knoxquest.runtime.ModPathResolver;
import io.github.xhthc.knoxquest.runtime.ViewpointCompat;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCharCallback;
import org.lwjgl.glfw.GLFWMouseButtonCallback;
import org.lwjgl.glfw.GLFWScrollCallback;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjglx.opengl.Display;
import zombie.core.Core;
import zombie.input.Mouse;

import java.awt.Font;
import java.io.ByteArrayInputStream;
import java.nio.file.LinkOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Isolated Dear ImGui host + Knox Field Atlas.
 *
 * <p>Coexistence invariants:
 * <ul>
 *   <li>Owns a private {@link ImGuiContext} + {@link ImGuiImplGl3} ("#version 130") on RenderThread.</li>
 *   <li>Never installs {@code ImGuiImplGlfw}; chains {@code GLFWCharCallback} &amp; {@code GLFWScrollCallback}.</li>
 *   <li>Saves/restores {@code ImGui.getCurrentContext()} and {@code GL_DRAW_FRAMEBUFFER_BINDING} in {@code finally}.</li>
 *   <li>Skips cleanly when {@code Core.isImGui()} (-debug ImGui) is active.</li>
 *   <li>Fail-closed circuit breaker disables overlay after repeated errors instead of crashing PZ.</li>
 * </ul>
 */
public final class KnoxQuestOverlay {
    private static final int MAX_CONSECUTIVE_ERRORS = 5;
    public static final LiveProgressStore STORE = new LiveProgressStore();
    private static final ItemTextureCache TEX_CACHE = new ItemTextureCache();
    private static final FieldAtlas ATLAS = new FieldAtlas(STORE, TEX_CACHE);
    private static final Set<String> LOGGED_ERRORS = ConcurrentHashMap.newKeySet();

    // One-shot liveness log to prove Patch_DisplayUpdate executed on Display.update(boolean)
    private static volatile boolean loggedDisplayPatchActive;

    // Cross-thread overlay toggle state (read from MainThread/Lua, updated on RenderThread/Lua)
    private static final Object OPEN_LOCK = new Object();
    private static volatile boolean open;
    public static volatile boolean pauseBook;
    private static volatile boolean disabledByCircuitBreaker;
    private static int consecutiveErrors;

    // RenderThread-only ImGui host resources
    private static boolean initialized;
    private static long boundWindow;
    private static org.lwjgl.opengl.GLCapabilities boundGL;
    static void copyText(String value) { GLFW.glfwSetClipboardString(boundWindow,value); }
    static String clipboard() { return java.util.Objects.toString(GLFW.glfwGetClipboardString(boundWindow),""); }
    private static ImGuiContext context;
    private static ImGuiImplGl3 backend;
    record Faces(ImFont heading, ImFont body, ImFont bold, ImFont label, String name) {}
    private static final short[] RANGES={0x20,0x17f,0x400,0x4ff,0x2010,0x2026,0x2116,0x2116,0};
    private record GameState(boolean inGame,boolean client,boolean dead,boolean pauseMenu,boolean typing,String language) {}
    private static volatile GameState game=new GameState(false,false,false,false,false,"EN");
    private static volatile boolean refreshLabels;
    private static volatile boolean modsDirty=true;
    private static volatile boolean allowed=true;
    private static double lastTime;

    // Chained GLFW callbacks (never leak or replace without forwarding)
    private static GLFWCharCallback charCallback;
    private static GLFWCharCallback prevCharCallback;
    private static GLFWScrollCallback scrollCallback;
    private static GLFWScrollCallback prevScrollCallback;
    private static GLFWMouseButtonCallback mouseCallback, prevMouseCallback;
    private static boolean inMouseCallback, inCharCallback, inScrollCallback;
    private record Press(int button,float x,float y) {}
    private static final java.util.concurrent.ArrayBlockingQueue<Press> presses=new java.util.concurrent.ArrayBlockingQueue<>(32);
    static void discardClicks() { presses.removeIf(p -> p.button()<=1); }
    private static final ConcurrentLinkedQueue<Integer> TYPED_CHARS = new ConcurrentLinkedQueue<>();
    private static final Object SCROLL_LOCK = new Object();
    private static double pendingScrollY;

    // Edge-triggered hotkey latches
    private static boolean prevToggle;
    private static ClientPrefs startupPrefs;
    private static boolean prevEsc;
    private static final Navigation.Escape escape=new Navigation.Escape();
    private static boolean prevReloadChord;
    private static boolean prevDiagChord;
    private static boolean prevSearch, prevBack, prevEnter, prevHome;
    private static int editChord,inspectKey;

    // UI state (RenderThread only)
    private static boolean langInitialized;
    private static boolean showDiagnostics;
    // Reusable buffers to avoid per-frame allocations on RenderThread
    private static final int[] WIN_W = new int[1];
    private static final int[] WIN_H = new int[1];
    private static final int[] FB_W = new int[1];
    private static final int[] FB_H = new int[1];
    private static final double[] CURSOR_X = new double[1];
    private static final double[] CURSOR_Y = new double[1];

    // Diagnostics telemetry (RenderThread only)
    private static float lastFrameMs;
    private static int lastFboBefore;
    private static int lastFboAfter;

    private KnoxQuestOverlay() {
    }

    public static boolean isOpen() {
        return open && !disabledByCircuitBreaker;
    }

    public static void setOpen(boolean value) {
        synchronized (OPEN_LOCK) {
            if (!disabledByCircuitBreaker) {
                open = value && allowed;
            }
        }
    }

    public static void toggleOpen() {
        synchronized (OPEN_LOCK) {
            if (!disabledByCircuitBreaker) {
                open = !open && allowed;
            }
        }
    }

    public static void clearTextures() {
        TEX_CACHE.clear();
    }

    /** MainThread helper: pre-warm reward item display names before RenderThread draws receipts. */
    public static void warmReceiptNames(String data) {
        if (data == null || data.isEmpty()) return;
        for (String token : data.split(";")) {
            int sep = token.indexOf('=');
            if (sep < 1) continue;
            String item = token.substring(0, sep).replace("%3D", "=").replace("%3B", ";").replace("%25", "%");
            TEX_CACHE.warmName(item);
        }
    }

    public static boolean shouldSwallowInput() {
        return isOpen() && !gameTyping();
    }

    public static boolean shouldSwallowKey(int key,boolean down) {
        return key==org.lwjglx.input.Keyboard.KEY_ESCAPE && escape.swallow(down) || down && shouldSwallowInput();
    }

    private static void pollEscape(boolean pressed) {
        if (!pressed && prevEsc) escape.released();
        if (pressed && !prevEsc && shouldSwallowInput() && !ATLAS.escape()) {
            escape.consume();
            open=false;
        }
        prevEsc=pressed;
    }

    private static boolean gameTyping() {
        return game.typing;
    }

    private static boolean readGameTypingMainThread() {
        try {
            var box=Core.currentTextEntryBox;
            return box!=null && box.isEditable() && box.isDoingTextEntry();
        } catch (Throwable unavailable) { return false; }
    }

    private static boolean readPauseMenuMainThread() {
        try {
            var ui=zombie.ui.UIManager.getUI();
            if (ui==null) return false;
            for (int i=0;i<ui.size();i++) {
                var el=ui.get(i);
                if (el instanceof zombie.ui.UIElement elem && Boolean.TRUE.equals(elem.isVisible())) {
                    var tbl=elem.getTable();
                    if (tbl!=null && "MainScreen".equals(tbl.rawget("Type")) && Boolean.TRUE.equals(tbl.rawget("inGame"))) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) { }
        return false;
    }

    public static boolean needsModalCursor() {
        return isOpen() && zombie.network.GameClient.client && zombie.characters.IsoPlayer.getInstance() != null
                && ViewpointCompat.isViewpointDetected();
    }

    /**
     * Called from {@code Patch_MouseUpdate} on {@code Mouse.update()} exit.
     * Mirrors Viewpoint's safe {@code buttonDownStates} clearing pattern.
     */
    public static void swallowGameMouse() {
        // Translator, text-entry box, pause menu, mod roots and item textures are read on MainThread only.
        var old=game;
        String code=old.language;
        try {
            var language=zombie.core.Translator.getLanguage();
            if (language!=null && language.name()!=null) code=language.name();
        } catch (Throwable unavailable) { logOnce("Game language",unavailable); }
        boolean langChanged=!old.language.equals(code);
        if (langChanged) {
            refreshLabels=false;
            ItemLookup.current=new ItemLookup();
        } else if (refreshLabels) {
            refreshLabels=false;
            ItemLookup.current=ItemLookup.preservingRecipes(ItemLookup.current);
        }
        boolean client=old.client, playing=old.inGame, dead=old.dead;
        try {
            client=zombie.network.GameClient.client;
            var player=zombie.characters.IsoPlayer.getInstance();
            dead=player!=null && player.isDead();
            playing=client || player!=null;
        } catch (Throwable unavailable) { logOnce("Game state",unavailable); }
        boolean pauseMenu=playing && readPauseMenuMainThread();
        boolean typing=readGameTypingMainThread();
        if (old.inGame!=playing || old.client!=client || old.dead!=dead || old.pauseMenu!=pauseMenu
                || old.typing!=typing || langChanged) {
            if (old.inGame!=playing || old.client!=client) modsDirty=true;
            game=new GameState(playing,client,dead,pauseMenu,typing,code);
        }
        if (modsDirty) {
            modsDirty=false;
            try { ModPathResolver.refreshSnapshot(); } catch (Throwable unavailable) { logOnce("Mod snapshot",unavailable); }
        }
        try { TEX_CACHE.pollMainThread(); } catch (Throwable unavailable) { logOnce("Texture poll",unavailable); }
        if (dead || pauseMenu) {
            setOpen(false);
            return;
        }
        if (!isOpen()) {
            return;
        }
        try {
            if (Mouse.buttonDownStates != null) {
                Arrays.fill(Mouse.buttonDownStates, false);
            }
            Mouse.wheelDelta = 0;
        } catch (Throwable t) {
            logOnce("swallowGameMouse", t);
        }
    }

    /**
     * RenderThread entry point called from {@code Patch_DisplayUpdate} on
     * {@code Display.update(boolean)} {@code @OnEnter} (non-recursive).
     */
    public static void onDisplayUpdate() {
        if (!loggedDisplayPatchActive) {
            loggedDisplayPatchActive = true;
            System.out.println("[KnoxQuest] Patch_DisplayUpdate active on Display.update(boolean)");
        }
        if (disabledByCircuitBreaker) {
            return;
        }
        try {
            if (!Display.isCreated()) {
                return;
            }
            long window = Display.getWindow();
            if (window == 0L) {
                return;
            }
            // Respect vanilla -debug ImGui mode cleanly
            if (isVanillaDebugImGuiActive()) {
                open = false;
                return;
            }

            var state=game;
            ATLAS.inGame=state.inGame; ATLAS.multiplayer=state.client;
            if (!ATLAS.gameLanguage.equals(state.language)) {
                ATLAS.gameLanguage=state.language;
                ATLAS.refreshNames();
            }
            if (state.dead || state.pauseMenu) setOpen(false);
            STORE.mainMenu(!state.inGame);
            STORE.multiplayer(state.client);
            if (STORE.needsBook()) reloadData();
            loadPrefs();
            ATLAS.drainUpdates();
            pollHotkeys(window);
            if (!open) {
                presses.clear();
                TYPED_CHARS.clear();
                ATLAS.dragging = false;
                if (!ATLAS.hasOverlay(STORE.getSnapshot())) return;
            }

            if (!initialized || boundWindow != window || boundGL!=Display.capabilities) {
                initHost(window);
            }
            if (!initialized || context == null || backend == null) {
                return;
            }

            renderIsolatedFrame(window, isOpen());
            consecutiveErrors = 0;
        } catch (Throwable t) {
            consecutiveErrors++;
            logOnce("onDisplayUpdate:" + t.getClass().getSimpleName() + ":" + t.getMessage(), t);
            if (consecutiveErrors >= MAX_CONSECUTIVE_ERRORS) {
                disabledByCircuitBreaker = true;
                open = false;
                System.err.println("[KnoxQuest] Circuit breaker tripped after "
                        + consecutiveErrors + " consecutive errors; overlay disabled for this session.");
            }
        }
    }

    private static boolean isVanillaDebugImGuiActive() {
        try {
            return Core.isImGui();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Path prefsPath() {
        var snap=ModPathResolver.cachedSnapshot();
        if (snap!=null && snap.cacheDir()!=null) return snap.cacheDir().resolve("KnoxQuest").resolve("prefs.json");
        return Path.of(zombie.ZomboidFileSystem.instance.getCacheDir(),"KnoxQuest","prefs.json");
    }

    private static void loadPrefs() {
        if (langInitialized || STORE.getSnapshot()==null) return;
        try {
            Path path=prefsPath();
            if (startupPrefs==null) startupPrefs=ClientPrefs.load(path);
            STORE.suppressAutoclaim(startupPrefs.suppressAllAutoclaim);
            ATLAS.loadPrefs(path);
        }
        catch (Throwable t) { logOnce("HUD preferences", t); }
        langInitialized=true;
    }

    private static int toggleCode(String key) {
        return switch (key) {
            case "K" -> GLFW.GLFW_KEY_K;
            case "J" -> GLFW.GLFW_KEY_J;
            case "F8" -> GLFW.GLFW_KEY_F8;
            case "Home" -> GLFW.GLFW_KEY_HOME;
            default -> GLFW.GLFW_KEY_F9;
        };
    }

    private static void pollToggle(boolean pressed) {
        if (!allowed) open=false;
        else if (pressed && !prevToggle && !gameTyping() && (!open || !ATLAS.typing())) toggleOpen();
        prevToggle=pressed;
    }

    private static void pollHotkeys(long window) {
        if (!langInitialized && startupPrefs==null) {
            try {
                startupPrefs=ClientPrefs.load(prefsPath());
                STORE.suppressAutoclaim(startupPrefs.suppressAllAutoclaim);
            }
            catch (RuntimeException | LinkageError unavailable) { startupPrefs=new ClientPrefs(); }
        }
        var state=game;
        allowed=!state.dead && !state.pauseMenu && (langInitialized?ATLAS.canOpen():startupPrefs.canOpen(ATLAS.inGame));
        int key=toggleCode(langInitialized?ATLAS.toggleKey():startupPrefs.toggleKey);
        pollToggle(down(window,key));
        pollEscape(down(window,GLFW.GLFW_KEY_ESCAPE));

        if (!shouldSwallowInput()) {
            editChord=0;
            prevReloadChord = false;
            prevDiagChord = false;
            return;
        }

        boolean ctrl = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
        boolean shift = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;

        boolean reloadChord = ctrl && !shift && GLFW.glfwGetKey(window, GLFW.GLFW_KEY_R) == GLFW.GLFW_PRESS;
        if (reloadChord && !prevReloadChord && ATLAS.packs==null) reload();
        prevReloadChord = reloadChord;

        boolean diagChord = ctrl && shift && GLFW.glfwGetKey(window, GLFW.GLFW_KEY_D) == GLFW.GLFW_PRESS;
        if (diagChord && !prevDiagChord) {
            showDiagnostics = !showDiagnostics;
        }
        prevDiagChord = diagChord;
        boolean search = ctrl && down(window, GLFW.GLFW_KEY_F);
        boolean back = down(window, GLFW.GLFW_KEY_BACKSPACE);
        boolean enter = down(window, GLFW.GLFW_KEY_ENTER);
        boolean home = key!=GLFW.GLFW_KEY_HOME && down(window, GLFW.GLFW_KEY_HOME);
        if (search && !prevSearch && ATLAS.editor==null) ATLAS.find();
        if (back && !prevBack) ATLAS.backspace();
        if (enter && !prevEnter) ATLAS.enter();
        if (home && !prevHome && ATLAS.canPan()) ATLAS.fit = true;
        prevSearch = search; prevBack = back; prevEnter = enter; prevHome = home;
        if (!ctrl && ATLAS.canPan()) {
            int dx = (down(window, GLFW.GLFW_KEY_A) || down(window, GLFW.GLFW_KEY_LEFT) ? 1 : 0)
                    - (down(window, GLFW.GLFW_KEY_D) || down(window, GLFW.GLFW_KEY_RIGHT) ? 1 : 0);
            int dy = (down(window, GLFW.GLFW_KEY_W) || down(window, GLFW.GLFW_KEY_UP) ? 1 : 0)
                    - (down(window, GLFW.GLFW_KEY_S) || down(window, GLFW.GLFW_KEY_DOWN) ? 1 : 0);
            ATLAS.pan(dx,dy);
        }
    }

    private static boolean down(long window, int key) { return GLFW.glfwGetKey(window,key) == GLFW.GLFW_PRESS; }

    static void invalidateLabels() {
        refreshLabels=true;
        ATLAS.refreshNames();
    }

    static void reload() {
        modsDirty=true;
        invalidateLabels();
        if (!STORE.ready()) STORE.retryCatalog();
        else if (ATLAS.editor==null) reloadData();
    }

    private static RenderSnapshot reloadData() {
        var snap=ModPathResolver.cachedSnapshot();
        Path modRoot=snap!=null?snap.modRoot():ModPathResolver.resolveModRoot();
        var mods=snap!=null?snap.mods():ModPathResolver.activeMods();
        var roots=snap!=null?snap.roots():ModPathResolver.activeRoots(mods);
        Path cache=snap!=null && snap.cacheDir()!=null?snap.cacheDir():prefsPath().getParent().getParent();
        TEX_CACHE.clear();
        STORE.cache(cache);
        return STORE.reloadFromDisk(modRoot,mods,roots);
    }

    private static void initHost(long window) {
        ImGuiContext shared = ImGui.getCurrentContext();
        long previous = shared.ptr;
        try {
            RenderSnapshot snap = STORE.getSnapshot();
            if (snap == null) {
                snap = reloadData();
            }
            loadPrefs();

            // B42 reuses one mutable JNI wrapper for both context queries and creation.
            // The no-arg native create owns a new font atlas; retain only the context pointer.
            boolean first=context==null;
            if (first) context = new ImGuiContext(ImGui.createContext().ptr);
            ImGui.setCurrentContext(context);

            ImGuiIO io = ImGui.getIO();
            io.setIniFilename(null);

            if (first) ATLAS.fonts=loadFonts(io.getFonts(),snap.book().root(),snap.book().theme());
            else {
                TEX_CACHE.clear();
                presses.clear(); TYPED_CHARS.clear(); ATLAS.dragging=false;
                synchronized (SCROLL_LOCK) { pendingScrollY=0; }
            }

            // Display.create destroys the old unshared GL context. Its names can now belong to the game.
            backend = new ImGuiImplGl3();
            backend.init("#version 130");

            // Only re-chain GLFW callbacks on a genuinely new window handle to avoid cycles with Viewpoint.
            if (shouldRechainCallbacks(boundWindow, window)) {
                installChainedCallbacks(window);
            }
            boundWindow = window;
            boundGL=Display.capabilities;
            lastTime = GLFW.glfwGetTime();
            initialized = true;
            System.out.println("[KnoxQuest] ImGui host initialized (font=" + (ATLAS.fonts.isEmpty()?"ASCII":ATLAS.faces().name())
                    + ", cyrillic=" + !ATLAS.fonts.isEmpty()
                    + ", viewpoint=" + ViewpointCompat.isViewpointDetected() + ")");
        } finally {
            restoreContext(shared, previous);
        }
    }

    private static void restoreContext(ImGuiContext shared, long previous) {
        // Viewpoint 0.1.7.2 also retains this wrapper, so restore its pointer as well as native state.
        shared.ptr = previous;
        ImGui.setCurrentContext(shared);
    }

    private static byte[] readFont(Path dir,String name) {
        if (!name.matches("[A-Za-z0-9_-]+\\.ttf")) return null;
        try {
            Path file=dir.resolve(name);
            boolean cjk=name.equals("fallback_cjk.ttf");
            if (!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS) || Files.size(file)>(cjk?25_165_824:8_388_608)) return null;
            byte[] data=Files.readAllBytes(file);
            // Reject broken or Latin-only files before passing the bytes to the native rasterizer.
            Font face=Font.createFont(Font.TRUETYPE_FONT,new ByteArrayInputStream(data));
            if (cjk) return data;
            if (face.canDisplayUpTo("KnoxQuest 0123456789 \u0401\u0451«»—…")!=-1) return null;
            for (int c=0x410;c<=0x44f;c++) if (!face.canDisplay(c)) return null;
            return data;
        } catch (Exception | LinkageError e) { logOnce("font: "+name,e); return null; }
    }

    private static ImFont bake(ImFontAtlas atlas,byte[] data,float size,byte[] cjk,short[] ranges) {
        var cfg=new ImFontConfig();
        try {
            cfg.setOversampleH(3); cfg.setOversampleV(2); cfg.setPixelSnapH(true);
            ImFont face=atlas.addFontFromMemoryTTF(data,size,cfg,RANGES);
            if (face==null || face.isNotValidPtr()) throw new IllegalStateException("Invalid font handle");
            if (cjk!=null) {
                cfg.setMergeMode(true);
                if (atlas.addFontFromMemoryTTF(cjk,size,cfg,ranges).isNotValidPtr()) throw new IllegalStateException("Invalid CJK font");
            }
            return face;
        } finally { cfg.destroy(); }
    }

    static Map<String,Faces> loadFonts(ImFontAtlas atlas,Path root,ThemeData theme) {
        atlas.clear();
        try {
            Path dir=root.resolve("media/fonts");
            byte[] cjk=readFont(dir,"fallback_cjk.ttf");
            var glyphs=new imgui.ImFontGlyphRangesBuilder();
            if (cjk!=null) {
                // Bake the loaded dictionaries, not the entire CJK block for every preset and weight.
                glyphs.addRanges(new short[]{0x3000,0x30ff,0});
                var snap=STORE.getSnapshot();
                if (snap!=null) for (var dict:snap.book().strings().values()) dict.values().forEach(glyphs::addText);
            }
            short[] ranges=cjk==null?null:glyphs.buildRanges();
            var baked=new LinkedHashMap<FontFiles,Faces>();
            var result=new LinkedHashMap<String,Faces>();
            for (String preset:ClientPrefs.THEMES) {
                var files=theme.fonts().get(preset);
                var faces=baked.computeIfAbsent(files,f -> {
                    byte[] bold=readFont(dir,f.bold());
                    if (bold==null) return null;
                    byte[] body=readFont(dir,f.body());
                    if (body==null || Arrays.equals(body,bold)) return null;
                    byte[] heading=f.heading().equals(f.bold())?bold:readFont(dir,f.heading());
                    return new Faces(bake(atlas,heading==null?bold:heading,theme.titleSizePx(),cjk,ranges),
                            bake(atlas,body,theme.baseSizePx(),cjk,ranges),bake(atlas,bold,theme.baseSizePx(),cjk,ranges),
                            bake(atlas,body,theme.labelSizePx(),cjk,ranges),f.body());
                });
                if (faces!=null) result.put(preset,faces);
            }
            if (result.isEmpty()) {
                byte[] legacy=readFont(dir,"Inter-Regular.ttf");
                if (legacy!=null) {
                    ImFont body=bake(atlas,legacy,theme.baseSizePx(),cjk,ranges);
                    result.put(ClientPrefs.THEMES.getFirst(),new Faces(bake(atlas,legacy,theme.titleSizePx(),cjk,ranges),body,body,
                            bake(atlas,legacy,theme.labelSizePx(),cjk,ranges),"Inter-Regular.ttf"));
                }
            }
            if (!result.isEmpty() && atlas.build()) {
                for (String name:ClientPrefs.THEMES) result.putIfAbsent(name,result.firstEntry().getValue());
                return Map.copyOf(result);
            }
        } catch (RuntimeException | LinkageError e) { logOnce("font atlas",e); }
        atlas.clear(); atlas.addFontDefault(); atlas.build();
        return Map.of();
    }

    static boolean shouldRechainCallbacks(long currentWindow, long nextWindow) {
        return nextWindow != 0L && currentWindow != nextWindow;
    }

    private static void installChainedCallbacks(long window) {
        if (mouseCallback==null) {
            mouseCallback=GLFWMouseButtonCallback.create((win,button,action,mods) -> {
                if (inMouseCallback) return;
                inMouseCallback=true;
                try {
                    boolean swallow=false;
                    try {
                        if (isOpen() && action==GLFW.GLFW_PRESS) {
                            swallow=true;
                            if (button==0 || button==1 || button==3 || button==4) {
                                double[] x=new double[1],y=new double[1];
                                GLFW.glfwGetCursorPos(win,x,y);
                                presses.offer(new Press(button,(float)x[0],(float)y[0]));
                            }
                        }
                    } catch (Throwable t) { logOnce("mouse press",t); }
                    if (!swallow && prevMouseCallback!=null) prevMouseCallback.invoke(win,button,action,mods);
                } finally { inMouseCallback=false; }
            });
        }
        if (charCallback == null) {
            charCallback = GLFWCharCallback.create((win, codepoint) -> {
                if (inCharCallback) return;
                inCharCallback = true;
                try {
                    if (shouldSwallowInput()) {
                        TYPED_CHARS.offer(codepoint);
                        return;
                    }
                    if (prevCharCallback != null) {
                        prevCharCallback.invoke(win, codepoint);
                    }
                } finally { inCharCallback = false; }
            });
        }
        if (scrollCallback == null) {
            scrollCallback = GLFWScrollCallback.create((win, xoff, yoff) -> {
                if (inScrollCallback) return;
                inScrollCallback = true;
                try {
                    if (open && !disabledByCircuitBreaker) {
                        synchronized (SCROLL_LOCK) {
                            pendingScrollY += yoff;
                        }
                        return;
                    }
                    if (prevScrollCallback != null) {
                        prevScrollCallback.invoke(win, xoff, yoff);
                    }
                } finally { inScrollCallback = false; }
            });
        }
        // Reset previous handles before chaining a new window; never free another mod's listener.
        prevMouseCallback = null;
        prevCharCallback = null;
        prevScrollCallback = null;
        var mouse=GLFW.glfwSetMouseButtonCallback(window,mouseCallback);
        if (mouse!=null && mouse.address()!=mouseCallback.address()) prevMouseCallback=mouse;
        var chars=GLFW.glfwSetCharCallback(window,charCallback);
        if (chars!=null && chars.address()!=charCallback.address()) prevCharCallback=chars;
        var scroll=GLFW.glfwSetScrollCallback(window,scrollCallback);
        if (scroll!=null && scroll.address()!=scrollCallback.address()) prevScrollCallback=scroll;
    }

    private static void renderIsolatedFrame(long window, boolean interactive) {
        GLFW.glfwGetWindowSize(window, WIN_W, WIN_H);
        GLFW.glfwGetFramebufferSize(window, FB_W, FB_H);
        if (WIN_W[0] <= 0 || WIN_H[0] <= 0 || FB_W[0] <= 0 || FB_H[0] <= 0) {
            return;
        }
        long startNs = System.nanoTime();
        ImGuiContext shared = ImGui.getCurrentContext();
        long previous = shared.ptr;
        int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        lastFboBefore = prevFbo;

        try {
            ImGui.setCurrentContext(context);
            float scrollY = feedInput(window,interactive);

            ImGui.newFrame();
            var frame = STORE.getSnapshot();
            if (interactive) ATLAS.draw(frame, scrollY, showDiagnostics, lastFrameMs, lastFboBefore, lastFboAfter);
            ATLAS.overlay(frame, interactive);

            ImGui.render();
            imgui.ImDrawData drawData = ImGui.getDrawData();
            if (drawData != null) {
                GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, 0);
                try {
                    backend.renderDrawData(drawData);
                } finally {
                    ImGui.freeDrawData(drawData);
                    GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevFbo);
                }
            }
            lastFboAfter = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            lastFrameMs = (System.nanoTime() - startNs) / 1_000_000.0f;
        } finally {
            // Ensure draw FBO and previous ImGuiContext are always restored even on exception
            try { GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevFbo); }
            finally { restoreContext(shared, previous); }
        }
    }

    private static float feedInput(long window, boolean interactive) {
        ImGuiIO io = ImGui.getIO();
        GLFW.glfwGetWindowSize(window, WIN_W, WIN_H);
        GLFW.glfwGetFramebufferSize(window, FB_W, FB_H);
        int ww = Math.max(1, WIN_W[0]);
        int wh = Math.max(1, WIN_H[0]);
        float scale=ATLAS.scale();
        io.setDisplaySize(ww/scale,wh/scale);
        io.setDisplayFramebufferScale(FB_W[0]*scale/ww, FB_H[0]*scale/wh);

        double now = GLFW.glfwGetTime();
        float dt = (float) (now - lastTime);
        lastTime = now;
        io.setDeltaTime(dt > 0.0f && dt < 0.5f ? dt : (1.0f / 60.0f));

        if (!interactive) {
            io.setMousePos(-Float.MAX_VALUE,-Float.MAX_VALUE);
            for (int button=0;button<3;button++) io.setMouseDown(button,false);
            return 0;
        }

        GLFW.glfwGetCursorPos(window, CURSOR_X, CURSOR_Y);
        io.setMousePos((float) CURSOR_X[0]/scale, (float) CURSOR_Y[0]/scale);
        var press=presses.poll();
        if (press!=null) {
            if (press.button()==0) ATLAS.press(press.x()/scale,press.y()/scale);
            else if (press.button()==1) ATLAS.context(press.x()/scale,press.y()/scale);
            else ATLAS.history(press.button()==4);
        }
        io.setMouseDown(0, GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS);
        io.setMouseDown(1, GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_RIGHT) == GLFW.GLFW_PRESS);
        io.setMouseDown(2, GLFW.glfwGetMouseButton(window, GLFW.GLFW_MOUSE_BUTTON_MIDDLE) == GLFW.GLFW_PRESS);

        float scrollY;
        synchronized (SCROLL_LOCK) {
            scrollY = (float) pendingScrollY;
            pendingScrollY = 0.0;
        }
        io.setMouseWheel(scrollY);

        io.setKeyCtrl(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS);
        io.setKeyShift(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);
        io.setKeyAlt(GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_ALT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_ALT) == GLFW.GLFW_PRESS);
        ATLAS.rightAlt=down(window,GLFW.GLFW_KEY_RIGHT_ALT);
        int inspect=down(window,GLFW.GLFW_KEY_U)?'U':down(window,GLFW.GLFW_KEY_R)?'R':0;
        ATLAS.inspectKey=inspect!=inspectKey && !io.getKeyCtrl() && !io.getKeyAlt() && !io.getWantTextInput()
                && !ATLAS.typing() && !gameTyping()?inspect:0;
        inspectKey=inspect;
        int chord=0;
        if (ATLAS.packs==null && ATLAS.editor!=null && !ATLAS.inspector.modal() && !gameTyping() && (io.getKeyCtrl() || io.getKeyAlt())) {
            String keys=io.getKeyCtrl()?"ZYSCV":"CR";
            for (int i=0;i<keys.length();i++) if (down(window,keys.charAt(i))) chord=keys.charAt(i);
            if (chord!=0 && chord!=editChord) ATLAS.editor.key((char)chord,io.getKeyCtrl(),io.getKeyShift(),io.getKeyAlt());
        }
        editChord=chord;

        Integer cp;
        while ((cp = TYPED_CHARS.poll()) != null) {
            ATLAS.type(cp);
        }
        return scrollY;
    }

    private static void logOnce(String key, Throwable t) {
        if (LOGGED_ERRORS.add(key)) {
            System.err.println("[KnoxQuest] Error (" + key + "): " + t);
            t.printStackTrace(System.err);
        }
    }
}
