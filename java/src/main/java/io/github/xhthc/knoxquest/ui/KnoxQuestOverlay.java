package io.github.xhthc.knoxquest.ui;

import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImFontAtlas;
import imgui.ImFontConfig;
import imgui.ImFontGlyphRangesBuilder;
import imgui.ImGui;
import imgui.ImGuiIO;
import imgui.ImVec2;
import imgui.flag.ImDrawFlags;
import imgui.flag.ImGuiCol;
import imgui.flag.ImGuiCond;
import imgui.flag.ImGuiMouseButton;
import imgui.flag.ImGuiStyleVar;
import imgui.flag.ImGuiWindowFlags;
import imgui.gl3.ImGuiImplGl3;
import imgui.internal.ImGuiContext;
import io.github.xhthc.knoxquest.core.GraphCamera;
import io.github.xhthc.knoxquest.core.QuestModel;
import io.github.xhthc.knoxquest.core.QuestModel.ChapterData;
import io.github.xhthc.knoxquest.core.QuestModel.QuestNode;
import io.github.xhthc.knoxquest.core.QuestModel.QuestState;
import io.github.xhthc.knoxquest.core.QuestModel.RenderSnapshot;
import io.github.xhthc.knoxquest.core.QuestModel.RewardSpec;
import io.github.xhthc.knoxquest.core.QuestModel.TaskSpec;
import io.github.xhthc.knoxquest.core.QuestModel.ThemeData;
import io.github.xhthc.knoxquest.core.SnapshotStore;
import io.github.xhthc.knoxquest.runtime.ItemTextureCache;
import io.github.xhthc.knoxquest.runtime.ItemTextureCache.IconTex;
import io.github.xhthc.knoxquest.runtime.ModPathResolver;
import io.github.xhthc.knoxquest.runtime.ViewpointCompat;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWCharCallback;
import org.lwjgl.glfw.GLFWScrollCallback;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjglx.opengl.Display;
import zombie.core.Core;
import zombie.input.Mouse;

import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Isolated Dear ImGui host + interactive 4-node DAG canvas for KnoxQuest Phase 1.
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
    private static final SnapshotStore STORE = new SnapshotStore();
    private static final ItemTextureCache TEX_CACHE = new ItemTextureCache();
    private static final GraphCamera CAMERA = new GraphCamera();
    private static final Set<String> LOGGED_ERRORS = ConcurrentHashMap.newKeySet();

    // Re-entrancy guard: Display.update() delegates to Display.update(boolean); run once per frame
    private static int displayUpdateDepth;

    // Cross-thread overlay toggle state (read from MainThread/Lua, updated on RenderThread/Lua)
    private static volatile boolean open;
    private static volatile boolean disabledByCircuitBreaker;
    private static int consecutiveErrors;

    // RenderThread-only ImGui host resources
    private static boolean initialized;
    private static long boundWindow;
    private static ImGuiContext context;
    private static ImGuiImplGl3 backend;
    private static ImFont loadedFont;
    private static String loadedFontName = "ImGui Default (ASCII)";
    private static boolean cyrillicFontLoaded;
    private static double lastTime;

    // Chained GLFW callbacks (never leak or replace without forwarding)
    private static GLFWCharCallback charCallback;
    private static GLFWCharCallback prevCharCallback;
    private static GLFWScrollCallback scrollCallback;
    private static GLFWScrollCallback prevScrollCallback;
    private static final ConcurrentLinkedQueue<Integer> TYPED_CHARS = new ConcurrentLinkedQueue<>();
    private static final Object SCROLL_LOCK = new Object();
    private static double pendingScrollY;

    // Edge-triggered hotkey latches
    private static boolean prevF9;
    private static boolean prevEsc;
    private static boolean prevReloadChord;
    private static boolean prevDiagChord;

    // UI state (RenderThread only)
    private static boolean useRussian;
    private static boolean langInitialized;
    private static boolean showDiagnostics;
    private static int selectedChapterIdx;
    private static String selectedQuestId;
    private static boolean cameraCenteredOnce;
    private static boolean draggingCanvas;
    private static double lastDragX;
    private static double lastDragY;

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
    private static int lastDrawnNodes;

    private KnoxQuestOverlay() {
    }

    public static boolean isOpen() {
        return open && !disabledByCircuitBreaker;
    }

    public static void setOpen(boolean value) {
        if (!disabledByCircuitBreaker) {
            open = value;
        }
    }

    public static void toggleOpen() {
        if (!disabledByCircuitBreaker) {
            open = !open;
        }
    }

    public static boolean shouldSwallowInput() {
        return open && !disabledByCircuitBreaker;
    }

    /**
     * Called from {@code Patch_MouseUpdate} on {@code Mouse.update()} exit.
     * Mirrors Viewpoint's safe {@code buttonDownStates} clearing pattern.
     */
    public static void swallowGameMouse() {
        if (!shouldSwallowInput()) {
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
     * RenderThread entry point called from {@code Patch_DisplayUpdate} ({@code Display.update()} {@code @OnEnter}).
     * Guarded by {@code displayUpdateDepth} because {@code Display.update()} calls {@code Display.update(boolean)}.
     */
    public static void onDisplayUpdateEnter() {
        if (displayUpdateDepth++ > 0) {
            return;
        }
        onDisplayUpdate();
    }

    public static void onDisplayUpdateExit() {
        if (displayUpdateDepth > 0) {
            displayUpdateDepth--;
        }
    }

    public static void onDisplayUpdate() {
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
                return;
            }

            pollHotkeys(window);
            if (!open) {
                draggingCanvas = false;
                return;
            }

            if (!initialized || boundWindow != window) {
                initHost(window);
            }
            if (!initialized || context == null || backend == null) {
                return;
            }

            RenderSnapshot snap = STORE.getSnapshot();
            if (snap == null) {
                snap = reloadData();
            }
            if (!langInitialized) {
                useRussian = ViewpointCompat.isRussianLanguageActive();
                langInitialized = true;
            }

            renderIsolatedFrame(window, snap);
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

    private static void pollHotkeys(long window) {
        boolean f9 = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_F9) == GLFW.GLFW_PRESS;
        if (f9 && !prevF9) {
            open = !open;
            if (open && STORE.getSnapshot() == null) {
                reloadData();
            }
        }
        prevF9 = f9;

        if (!open) {
            prevEsc = false;
            prevReloadChord = false;
            prevDiagChord = false;
            return;
        }

        boolean esc = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_ESCAPE) == GLFW.GLFW_PRESS;
        if (esc && !prevEsc) {
            open = false;
        }
        prevEsc = esc;

        boolean ctrl = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
        boolean shift = GLFW.glfwGetKey(window, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                || GLFW.glfwGetKey(window, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;

        boolean reloadChord = ctrl && !shift && GLFW.glfwGetKey(window, GLFW.GLFW_KEY_R) == GLFW.GLFW_PRESS;
        if (reloadChord && !prevReloadChord) {
            reloadData();
        }
        prevReloadChord = reloadChord;

        boolean diagChord = ctrl && shift && GLFW.glfwGetKey(window, GLFW.GLFW_KEY_D) == GLFW.GLFW_PRESS;
        if (diagChord && !prevDiagChord) {
            showDiagnostics = !showDiagnostics;
        }
        prevDiagChord = diagChord;
    }

    private static RenderSnapshot reloadData() {
        Path modRoot = ModPathResolver.resolveModRoot();
        TEX_CACHE.clear();
        RenderSnapshot snap = STORE.reloadFromDisk(modRoot);
        if (!snap.chapters.isEmpty() && selectedChapterIdx >= snap.chapters.size()) {
            selectedChapterIdx = 0;
        }
        return snap;
    }

    private static void initHost(long window) {
        ImGuiContext prev = ImGui.getCurrentContext();
        try {
            RenderSnapshot snap = STORE.getSnapshot();
            if (snap == null) {
                snap = reloadData();
            }

            context = ImGui.createContext();
            ImGui.setCurrentContext(context);

            ImGuiIO io = ImGui.getIO();
            io.setIniFilename(null);

            loadFonts(io, snap);

            backend = new ImGuiImplGl3();
            backend.init("#version 130");

            installChainedCallbacks(window);
            boundWindow = window;
            lastTime = GLFW.glfwGetTime();
            initialized = true;
            System.out.println("[KnoxQuest] ImGui host initialized (font=" + loadedFontName
                    + ", cyrillic=" + cyrillicFontLoaded
                    + ", viewpoint=" + ViewpointCompat.isViewpointDetected() + ")");
        } finally {
            ImGui.setCurrentContext(prev);
        }
    }

    private static void loadFonts(ImGuiIO io, RenderSnapshot snap) {
        ImFontAtlas atlas = io.getFonts();
        atlas.clear();
        loadedFont = null;
        cyrillicFontLoaded = false;
        loadedFontName = "ImGui Default (ASCII)";

        Path ttf = findFontFile(snap);
        if (ttf != null && Files.isRegularFile(ttf)) {
            ImFontGlyphRangesBuilder builder = new ImFontGlyphRangesBuilder();
            ImFontConfig cfg = new ImFontConfig();
            try {
                builder.addRanges(atlas.getGlyphRangesDefault());
                builder.addRanges(atlas.getGlyphRangesCyrillic());
                // Ensure explicit Cyrillic block + Russian typography punctuation
                builder.addRanges(new short[]{
                        (short) 0x0400, (short) 0x04FF,
                        (short) 0x00AB, (short) 0x00AB,
                        (short) 0x00BB, (short) 0x00BB,
                        (short) 0x2014, (short) 0x2014,
                        (short) 0x2026, (short) 0x2026,
                        0
                });
                short[] ranges = builder.buildRanges();
                float sizePx = snap != null ? Math.max(12f, Math.min(28f, snap.theme.baseSizePx)) : 15f;
                cfg.setOversampleH(2);
                cfg.setOversampleV(1);
                loadedFont = atlas.addFontFromFileTTF(ttf.toAbsolutePath().toString(), sizePx, cfg, ranges);
                if (loadedFont != null) {
                    cyrillicFontLoaded = true;
                    loadedFontName = ttf.getFileName().toString();
                }
            } catch (Throwable t) {
                logOnce("loadFonts:" + ttf.getFileName(), t);
            } finally {
                cfg.destroy();
            }
        }

        if (loadedFont == null) {
            atlas.addFontDefault();
        }
        atlas.build();
    }

    private static Path findFontFile(RenderSnapshot snap) {
        if (snap == null || snap.modRoot == null) {
            return null;
        }
        if (snap.theme != null && snap.theme.fontFile != null && !snap.theme.fontFile.isEmpty()) {
            Path direct = snap.modRoot.resolve(snap.theme.fontFile);
            if (Files.isRegularFile(direct)) {
                return direct;
            }
        }
        Path fontsDir = snap.modRoot.resolve("media").resolve("fonts");
        if (!Files.isDirectory(fontsDir)) {
            return null;
        }
        Path fallback = null;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(fontsDir, "*.ttf")) {
            for (Path p : ds) {
                if (!Files.isRegularFile(p)) {
                    continue;
                }
                String lower = p.getFileName().toString().toLowerCase();
                if (lower.contains("inter") && lower.contains("regular")) {
                    return p;
                }
                if (fallback == null) {
                    fallback = p;
                }
            }
        } catch (Throwable ignored) {
        }
        return fallback;
    }

    private static void installChainedCallbacks(long window) {
        if (charCallback == null) {
            charCallback = GLFWCharCallback.create((win, codepoint) -> {
                if (open && !disabledByCircuitBreaker) {
                    TYPED_CHARS.offer(codepoint);
                    return;
                }
                if (prevCharCallback != null) {
                    prevCharCallback.invoke(win, codepoint);
                }
            });
            prevCharCallback = GLFW.glfwSetCharCallback(window, charCallback);
        }
        if (scrollCallback == null) {
            scrollCallback = GLFWScrollCallback.create((win, xoff, yoff) -> {
                if (open && !disabledByCircuitBreaker) {
                    synchronized (SCROLL_LOCK) {
                        pendingScrollY += yoff;
                    }
                    return;
                }
                if (prevScrollCallback != null) {
                    prevScrollCallback.invoke(win, xoff, yoff);
                }
            });
            prevScrollCallback = GLFW.glfwSetScrollCallback(window, scrollCallback);
        }
    }

    private static void renderIsolatedFrame(long window, RenderSnapshot snap) {
        long startNs = System.nanoTime();
        ImGuiContext prevCtx = ImGui.getCurrentContext();
        int prevFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        lastFboBefore = prevFbo;

        try {
            ImGui.setCurrentContext(context);
            float scrollY = feedInput(window);

            ImGui.newFrame();
            if (loadedFont != null) {
                ImGui.pushFont(loadedFont);
            }
            try {
                drawOverlayWindow(snap, scrollY);
                if (showDiagnostics) {
                    drawDiagnosticsWindow(snap);
                }
            } finally {
                if (loadedFont != null) {
                    ImGui.popFont();
                }
            }

            ImGui.render();
            imgui.ImDrawData drawData = ImGui.getDrawData();
            if (drawData != null) {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
                try {
                    backend.renderDrawData(drawData);
                } finally {
                    ImGui.freeDrawData(drawData);
                    GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
                }
            }
            lastFboAfter = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            lastFrameMs = (System.nanoTime() - startNs) / 1_000_000.0f;
        } finally {
            // Ensure FBO and previous ImGuiContext are always restored even on exception
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
            ImGui.setCurrentContext(prevCtx);
        }
    }

    private static float feedInput(long window) {
        ImGuiIO io = ImGui.getIO();
        GLFW.glfwGetWindowSize(window, WIN_W, WIN_H);
        GLFW.glfwGetFramebufferSize(window, FB_W, FB_H);
        int ww = Math.max(1, WIN_W[0]);
        int wh = Math.max(1, WIN_H[0]);
        io.setDisplaySize(ww, wh);
        io.setDisplayFramebufferScale((float) FB_W[0] / ww, (float) FB_H[0] / wh);

        double now = GLFW.glfwGetTime();
        float dt = (float) (now - lastTime);
        lastTime = now;
        io.setDeltaTime(dt > 0.0f && dt < 0.5f ? dt : (1.0f / 60.0f));

        GLFW.glfwGetCursorPos(window, CURSOR_X, CURSOR_Y);
        io.setMousePos((float) CURSOR_X[0], (float) CURSOR_Y[0]);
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

        Integer cp;
        while ((cp = TYPED_CHARS.poll()) != null) {
            io.addInputCharacter(cp);
        }
        return scrollY;
    }

    private static void drawOverlayWindow(RenderSnapshot snap, float scrollY) {
        ThemeData theme = snap.theme;
        float dispW = ImGui.getIO().getDisplaySizeX();
        float dispH = ImGui.getIO().getDisplaySizeY();
        float winW = Math.max(760f, dispW * 0.84f);
        float winH = Math.max(480f, dispH * 0.82f);

        ImGui.setNextWindowPos((dispW - winW) * 0.5f, (dispH - winH) * 0.5f, ImGuiCond.FirstUseEver);
        ImGui.setNextWindowSize(winW, winH, ImGuiCond.FirstUseEver);

        ImGui.pushStyleColor(ImGuiCol.WindowBg, theme.panelBg);
        ImGui.pushStyleColor(ImGuiCol.ChildBg, theme.panelElevated);
        ImGui.pushStyleColor(ImGuiCol.Border, theme.borderSubtle);
        ImGui.pushStyleColor(ImGuiCol.Text, theme.textPrimary);
        ImGui.pushStyleColor(ImGuiCol.Button, theme.panelElevated);
        ImGui.pushStyleColor(ImGuiCol.ButtonHovered, theme.borderStrong);
        ImGui.pushStyleColor(ImGuiCol.ButtonActive, theme.accentPrimary);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowRounding, 8.0f);
        ImGui.pushStyleVar(ImGuiStyleVar.FrameRounding, 5.0f);
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, 12.0f, 10.0f);

        int flags = ImGuiWindowFlags.NoCollapse | ImGuiWindowFlags.NoTitleBar;
        try {
            if (!ImGui.begin("KnoxQuest##main", flags)) {
                ImGui.end();
                return;
            }

            // 1. Header bar
            drawHeaderBar(snap, theme);

            // 2. Non-fatal status/warning banners (font missing or JSON/DAG errors)
            if (!cyrillicFontLoaded) {
                ImGui.textColored(theme.stateInProgress,
                        "Font notice: No TTF found in mod/42/media/fonts/ — using ASCII fallback. Place Inter-Regular.ttf (OFL-1.1) for Cyrillic.");
            }
            if (!snap.errors.isEmpty()) {
                ImGui.textColored(0xFF5555FF, "Reload errors (" + snap.errors.size() + "): " + snap.errors.get(0));
            }
            ImGui.separator();

            // 3. Split layout: Graph canvas (left) + Detail drawer (right)
            float availW = ImGui.getContentRegionAvailX();
            float availH = Math.max(240f, ImGui.getContentRegionAvailY());
            float drawerW = Math.min(340f, Math.max(260f, availW * 0.30f));
            float canvasW = Math.max(300f, availW - drawerW - 10.0f);

            ChapterData activeChapter = snap.chapters.isEmpty()
                    ? null
                    : snap.chapters.get(Math.min(selectedChapterIdx, snap.chapters.size() - 1));

            if (activeChapter != null && !cameraCenteredOnce) {
                centerCameraOnChapter(activeChapter);
                cameraCenteredOnce = true;
            }
            if (activeChapter != null && (selectedQuestId == null || !activeChapter.questById.containsKey(selectedQuestId))) {
                selectedQuestId = activeChapter.quests.isEmpty() ? null : activeChapter.quests.get(0).id;
            }

            drawGraphCanvas(snap, activeChapter, canvasW, availH, scrollY);
            ImGui.sameLine(0.0f, 10.0f);
            drawDetailDrawer(snap, activeChapter, drawerW, availH);

            ImGui.end();
        } finally {
            ImGui.popStyleVar(3);
            ImGui.popStyleColor(7);
        }
    }

    private static void drawHeaderBar(RenderSnapshot snap, ThemeData theme) {
        String title = snap.tr("IGUI_KnoxQuest_Title", "KnoxQuest", useRussian);
        ImGui.textColored(theme.accentPrimary, title);
        ImGui.sameLine(0.0f, 14.0f);

        for (int i = 0; i < snap.chapters.size(); i++) {
            ChapterData ch = snap.chapters.get(i);
            String label = snap.tr(ch.titleKey, ch.titleFallback, useRussian);
            boolean active = (i == selectedChapterIdx);
            if (active) {
                ImGui.pushStyleColor(ImGuiCol.Button, theme.accentPrimary);
                ImGui.pushStyleColor(ImGuiCol.Text, 0xFF11151C);
            }
            if (ImGui.button(label + "##ch_" + i)) {
                selectedChapterIdx = i;
                cameraCenteredOnce = false;
            }
            if (active) {
                ImGui.popStyleColor(2);
            }
            ImGui.sameLine(0.0f, 6.0f);
        }

        if (ImGui.button("Reload (Ctrl+R)##kq_reload")) {
            reloadData();
        }
        ImGui.sameLine(0.0f, 6.0f);

        if (ImGui.button((useRussian ? "Lang: RU" : "Lang: EN") + "##kq_lang")) {
            useRussian = !useRussian;
        }
        ImGui.sameLine(0.0f, 6.0f);

        if (ImGui.button("Reset View##kq_reset_cam")) {
            cameraCenteredOnce = false;
        }
        ImGui.sameLine(0.0f, 10.0f);
        ImGui.textColored(theme.textSecondary, String.format("Zoom: %.0f%%", CAMERA.getZoom() * 100f));
        ImGui.sameLine(0.0f, 10.0f);
        ImGui.textColored(cyrillicFontLoaded ? theme.stateCompleted : theme.stateInProgress,
                cyrillicFontLoaded ? ("Font: " + loadedFontName) : "Font: ASCII Fallback");

        ImGui.sameLine(0.0f, 12.0f);
        if (ImGui.button("Diag##kq_diag")) {
            showDiagnostics = !showDiagnostics;
        }
        ImGui.sameLine(0.0f, 6.0f);
        if (ImGui.button("Close (F9/Esc)##kq_close")) {
            open = false;
        }
    }

    private static void centerCameraOnChapter(ChapterData chapter) {
        if (chapter == null || chapter.quests.isEmpty()) {
            CAMERA.reset(0f, 0f);
            return;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (QuestNode q : chapter.quests) {
            minX = Math.min(minX, q.x);
            maxX = Math.max(maxX, q.x);
            minY = Math.min(minY, q.y);
            maxY = Math.max(maxY, q.y);
        }
        CAMERA.reset((minX + maxX) * 0.5f, (minY + maxY) * 0.5f);
    }

    private static void drawGraphCanvas(
            RenderSnapshot snap, ChapterData chapter, float width, float height, float scrollY) {
        ThemeData theme = snap.theme;
        ImGui.pushStyleColor(ImGuiCol.ChildBg, theme.canvasBg);
        int childFlags = ImGuiWindowFlags.NoScrollbar | ImGuiWindowFlags.NoScrollWithMouse;
        ImGui.beginChild("##kq_canvas", width, height, true, childFlags);
        try {
            float originX = ImGui.getCursorScreenPosX();
            float originY = ImGui.getCursorScreenPosY();
            float availW = Math.max(1f, ImGui.getContentRegionAvailX());
            float availH = Math.max(1f, ImGui.getContentRegionAvailY());
            float maxX = originX + availW;
            float maxY = originY + availH;
            float centerX = originX + availW * 0.5f;
            float centerY = originY + availH * 0.5f;

            // Invisible interactive capture rect covering the canvas
            ImGui.invisibleButton("##kq_canvas_hit", availW, availH);
            boolean canvasHovered = ImGui.isItemHovered();

            float mx = ImGui.getMousePosX();
            float my = ImGui.getMousePosY();

            // Zoom-to-cursor on scroll wheel while hovered
            if (canvasHovered && scrollY != 0.0f) {
                CAMERA.zoomAtCursor(scrollY, mx, my, centerX, centerY);
            }

            // Detect node hover before handling background drag
            QuestNode hoveredNode = null;
            if (chapter != null && canvasHovered) {
                hoveredNode = findHoveredNode(chapter, theme, mx, my, centerX, centerY);
            }

            boolean leftDown = ImGui.isMouseDown(ImGuiMouseButton.Left);
            boolean midDown = ImGui.isMouseDown(ImGuiMouseButton.Middle);
            boolean leftClicked = canvasHovered && ImGui.isMouseClicked(ImGuiMouseButton.Left);

            if (leftClicked && hoveredNode != null) {
                selectedQuestId = hoveredNode.id;
                draggingCanvas = false;
            } else if (canvasHovered && (ImGui.isMouseClicked(ImGuiMouseButton.Middle)
                    || (leftClicked && hoveredNode == null))) {
                draggingCanvas = true;
                lastDragX = mx;
                lastDragY = my;
            }

            if (draggingCanvas) {
                if (leftDown || midDown) {
                    CAMERA.panByScreenDelta((float) (mx - lastDragX), (float) (my - lastDragY));
                    lastDragX = mx;
                    lastDragY = my;
                } else {
                    draggingCanvas = false;
                }
            }

            ImDrawList dl = ImGui.getWindowDrawList();
            dl.pushClipRect(originX, originY, maxX, maxY, true);
            try {
                drawGrid(dl, theme, originX, originY, maxX, maxY, centerX, centerY);
                lastDrawnNodes = 0;

                if (chapter == null) {
                    dl.addText(originX + 20f, originY + 20f, theme.textSecondary,
                            "No chapters loaded. Check mod/42/media/data/example_pack/ and press Ctrl+R.");
                } else {
                    SnapshotStore.LocalProgress progress = STORE.getProgress();

                    // 1. Dependency edges with directional arrowheads
                    for (QuestNode q : chapter.quests) {
                        float x2 = CAMERA.worldToScreenX(q.x, centerX);
                        float y2 = CAMERA.worldToScreenY(q.y, centerY);
                        float r2 = nodeRadiusPx(q, theme);
                        for (String depId : q.dependencies) {
                            QuestNode dep = chapter.questById.get(depId);
                            if (dep == null) {
                                continue;
                            }
                            float x1 = CAMERA.worldToScreenX(dep.x, centerX);
                            float y1 = CAMERA.worldToScreenY(dep.y, centerY);
                            float r1 = nodeRadiusPx(dep, theme);
                            QuestState depState = SnapshotStore.evaluateState(chapter, dep, progress);
                            int edgeCol = edgeColor(depState, theme);
                            drawDirectedEdge(dl, x1, y1, r1, x2, y2, r2, edgeCol,
                                    Math.max(1.5f, theme.edgeThicknessPx * CAMERA.getZoom()));
                        }
                    }

                    // 2. Quest nodes with frustum culling
                    for (QuestNode q : chapter.quests) {
                        float sx = CAMERA.worldToScreenX(q.x, centerX);
                        float sy = CAMERA.worldToScreenY(q.y, centerY);
                        float radius = nodeRadiusPx(q, theme);
                        if (!GraphCamera.isNodeVisible(sx, sy, radius + 36f, originX, originY, maxX, maxY)) {
                            continue;
                        }
                        lastDrawnNodes++;
                        boolean hovered = hoveredNode != null && hoveredNode.id.equals(q.id);
                        boolean selected = q.id.equals(selectedQuestId);
                        QuestState state = SnapshotStore.evaluateState(chapter, q, progress);
                        drawNode(dl, snap, theme, q, state, sx, sy, radius, hovered, selected);
                    }
                }
            } finally {
                dl.popClipRect();
            }
        } finally {
            ImGui.endChild();
            ImGui.popStyleColor();
        }
    }

    private static void drawGrid(
            ImDrawList dl, ThemeData theme,
            float minX, float minY, float maxX, float maxY,
            float centerX, float centerY) {
        float step = Math.max(16f, 48f * CAMERA.getZoom());
        float offX = (centerX + CAMERA.getPanX()) % step;
        float offY = (centerY + CAMERA.getPanY()) % step;
        for (float x = minX + ((offX - minX) % step + step) % step; x <= maxX; x += step) {
            dl.addLine(x, minY, x, maxY, theme.canvasGrid, 1.0f);
        }
        for (float y = minY + ((offY - minY) % step + step) % step; y <= maxY; y += step) {
            dl.addLine(minX, y, maxX, y, theme.canvasGrid, 1.0f);
        }
    }

    private static float nodeRadiusPx(QuestNode q, ThemeData theme) {
        return (theme.baseNodeSizePx * 0.5f) * q.size * CAMERA.getZoom();
    }

    private static QuestNode findHoveredNode(
            ChapterData chapter, ThemeData theme,
            float mx, float my, float centerX, float centerY) {
        for (int i = chapter.quests.size() - 1; i >= 0; i--) {
            QuestNode q = chapter.quests.get(i);
            float sx = CAMERA.worldToScreenX(q.x, centerX);
            float sy = CAMERA.worldToScreenY(q.y, centerY);
            float r = nodeRadiusPx(q, theme) * 1.05f;
            float dx = mx - sx;
            float dy = my - sy;
            if (dx * dx + dy * dy <= r * r) {
                return q;
            }
        }
        return null;
    }

    private static void drawDirectedEdge(
            ImDrawList dl,
            float x1, float y1, float r1,
            float x2, float y2, float r2,
            int col, float thickness) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1.0f) {
            return;
        }
        float ux = dx / len;
        float uy = dy / len;
        float sx = x1 + ux * (r1 + 3f);
        float sy = y1 + uy * (r1 + 3f);
        float ex = x2 - ux * (r2 + 5f);
        float ey = y2 - uy * (r2 + 5f);
        dl.addLine(sx, sy, ex, ey, col, thickness);

        // Directional arrowhead at destination edge
        float arrowLen = Math.max(7f, 10f * CAMERA.getZoom());
        float arrowW = arrowLen * 0.52f;
        float px = -uy;
        float py = ux;
        float bx = ex - ux * arrowLen;
        float by = ey - uy * arrowLen;
        dl.addTriangleFilled(
                ex, ey,
                bx + px * arrowW, by + py * arrowW,
                bx - px * arrowW, by - py * arrowW,
                col
        );
    }

    private static void drawNode(
            ImDrawList dl, RenderSnapshot snap, ThemeData theme, QuestNode q, QuestState state,
            float cx, float cy, float baseRadius, boolean hovered, boolean selected) {
        float r = hovered ? baseRadius * theme.hoverScale : baseRadius;
        int stateCol = stateColor(state, theme);
        int fillCol = state == QuestState.LOCKED
                ? QuestModel.withAlpha(theme.panelBg, 210)
                : theme.panelElevated;
        float borderThick = Math.max(1.5f, theme.borderThicknessPx * CAMERA.getZoom()) + (selected ? 1.5f : 0f);

        if (selected || hovered) {
            drawNodeShape(dl, q.shape, cx, cy, r + 4.5f,
                    QuestModel.withAlpha(stateCol, selected ? 70 : 45),
                    QuestModel.withAlpha(stateCol, selected ? 200 : 120), 1.5f);
        }
        drawNodeShape(dl, q.shape, cx, cy, r, fillCol, stateCol, borderThick);

        // Item icon via cached Texture.getID() or clean '?' fallback
        float iconHalf = r * 0.58f;
        IconTex icon = TEX_CACHE.get(q.icon);
        if (icon != null && icon.texId > 0) {
            int tint = state == QuestState.LOCKED ? 0x88FFFFFF : 0xFFFFFFFF;
            dl.addImage(icon.texId, cx - iconHalf, cy - iconHalf, cx + iconHalf, cy + iconHalf,
                    icon.u0, icon.v0, icon.u1, icon.v1, tint);
        } else {
            ImVec2 qSize = ImGui.calcTextSize("?");
            dl.addText(cx - qSize.x * 0.5f, cy - qSize.y * 0.5f, stateCol, "?");
        }

        // Small state checkmark dot on top-right when COMPLETE or CLAIMED
        if (state == QuestState.COMPLETE || state == QuestState.CLAIMED) {
            float br = Math.max(5f, r * 0.24f);
            dl.addCircleFilled(cx + r * 0.68f, cy - r * 0.68f, br, stateCol, 16);
            dl.addCircle(cx + r * 0.68f, cy - r * 0.68f, br, theme.canvasBg, 16, 1.5f);
        }

        // Centered title below node when zoom is readable
        if (CAMERA.getZoom() >= 0.45f) {
            String label = snap.tr(q.titleKey, q.id, useRussian);
            ImVec2 tSize = ImGui.calcTextSize(label);
            int txtCol = state == QuestState.LOCKED ? theme.textMuted : theme.textPrimary;
            dl.addText(cx - tSize.x * 0.5f, cy + r + 5f, txtCol, label);
        }
    }

    private static void drawNodeShape(
            ImDrawList dl, String shape, float cx, float cy, float r,
            int fillCol, int borderCol, float borderThick) {
        if ("circle".equals(shape)) {
            dl.addCircleFilled(cx, cy, r, fillCol, 32);
            dl.addCircle(cx, cy, r, borderCol, 32, borderThick);
        } else if ("square".equals(shape)) {
            dl.addRectFilled(cx - r, cy - r, cx + r, cy + r, fillCol, 0f, ImDrawFlags.None);
            dl.addRect(cx - r, cy - r, cx + r, cy + r, borderCol, 0f, ImDrawFlags.None, borderThick);
        } else if ("diamond".equals(shape)) {
            ImVec2[] pts = new ImVec2[]{
                    new ImVec2(cx, cy - r * 1.08f),
                    new ImVec2(cx + r * 1.08f, cy),
                    new ImVec2(cx, cy + r * 1.08f),
                    new ImVec2(cx - r * 1.08f, cy)
            };
            dl.addConvexPolyFilled(pts, 4, fillCol);
            dl.addPolyline(pts, 4, borderCol, ImDrawFlags.Closed, borderThick);
        } else if ("hexagon".equals(shape) || "gear".equals(shape)) {
            int sides = "gear".equals(shape) ? 8 : 6;
            ImVec2[] pts = new ImVec2[sides];
            for (int i = 0; i < sides; i++) {
                double a = (Math.PI * 2.0 * i) / sides - Math.PI / 6.0;
                pts[i] = new ImVec2(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r);
            }
            dl.addConvexPolyFilled(pts, sides, fillCol);
            dl.addPolyline(pts, sides, borderCol, ImDrawFlags.Closed, borderThick);
        } else {
            // rounded_square / rsquare default
            float rounding = Math.max(4f, r * 0.28f);
            dl.addRectFilled(cx - r, cy - r, cx + r, cy + r, fillCol, rounding, ImDrawFlags.RoundCornersAll);
            dl.addRect(cx - r, cy - r, cx + r, cy + r, borderCol, rounding, ImDrawFlags.RoundCornersAll, borderThick);
        }
    }

    private static void drawDetailDrawer(RenderSnapshot snap, ChapterData chapter, float width, float height) {
        ThemeData theme = snap.theme;
        ImGui.beginChild("##kq_drawer", width, height, true);
        try {
            if (chapter == null || selectedQuestId == null || !chapter.questById.containsKey(selectedQuestId)) {
                ImGui.textColored(theme.textSecondary, "Select a quest node on the canvas.");
                return;
            }
            QuestNode q = chapter.questById.get(selectedQuestId);
            QuestState state = STORE.evaluateState(chapter, q);

            ImGui.textColored(theme.textPrimary, snap.tr(q.titleKey, q.id, useRussian));
            ImGui.textColored(stateColor(state, theme), "State: " + state.name());
            ImGui.textColored(theme.textMuted, "ID: " + q.id + "  |  Shape: " + q.shape);
            ImGui.separator();

            ImGui.textWrapped(snap.tr(q.descKey, "", useRussian));
            ImGui.dummy(0f, 8f);

            ImGui.textColored(theme.accentPrimary, "Tasks");
            for (TaskSpec t : q.tasks) {
                ImGui.textWrapped("- [" + t.type + "] " + t.summary);
            }

            ImGui.dummy(0f, 6f);
            ImGui.textColored(theme.accentPrimary, "Rewards");
            for (RewardSpec r : q.rewards) {
                ImGui.textWrapped("- [" + r.type + "] " + r.summary);
            }

            ImGui.dummy(0f, 10f);
            ImGui.separator();
            ImGui.textColored(theme.textSecondary, "Phase 1 Local State Demo:");

            if (state == QuestState.LOCKED) {
                ImGui.textColored(theme.textMuted, "Complete prerequisites first:");
                for (String dep : q.dependencies) {
                    ImGui.textColored(theme.textMuted, "  * " + dep);
                }
            } else if (state == QuestState.AVAILABLE) {
                if (ImGui.button("Complete (Mock Checkmark)##kq_btn_complete", -1f, 30f)) {
                    STORE.markComplete(q.id);
                }
            } else if (state == QuestState.COMPLETE) {
                ImGui.pushStyleColor(ImGuiCol.Button, theme.stateClaimable);
                ImGui.pushStyleColor(ImGuiCol.Text, 0xFF11151C);
                if (ImGui.button("Claim Reward (Mock)##kq_btn_claim", -1f, 30f)) {
                    STORE.markClaimed(q.id);
                }
                ImGui.popStyleColor(2);
            } else if (state == QuestState.CLAIMED) {
                ImGui.textColored(theme.stateCompleted, "Claimed!");
                if (ImGui.button("Reset Node##kq_btn_reset_one", -1f, 26f)) {
                    STORE.resetQuest(q.id);
                }
            }

            ImGui.dummy(0f, 6f);
            if (ImGui.button("Reset All Demo States##kq_btn_reset_all", -1f, 24f)) {
                STORE.resetAllProgress();
            }
        } finally {
            ImGui.endChild();
        }
    }

    private static void drawDiagnosticsWindow(RenderSnapshot snap) {
        ImGui.setNextWindowPos(20f, 20f, ImGuiCond.FirstUseEver);
        ImGui.setNextWindowSize(360f, 195f, ImGuiCond.FirstUseEver);
        int flags = ImGuiWindowFlags.NoCollapse;
        if (ImGui.begin("KnoxQuest Diagnostics (Ctrl+Shift+D)##kq_diag_win", flags)) {
            ImGui.text(String.format("ImGui Frame Time: %.3f ms", lastFrameMs));
            ImGui.text("Nodes (drawn / total): " + lastDrawnNodes + " / " + snap.totalNodes
                    + " (DAG depth " + snap.maxDagDepth + ")");
            ImGui.text("FBO before / after: " + lastFboBefore + " / " + lastFboAfter);
            ImGui.text("Viewpoint detected: " + ViewpointCompat.isViewpointDetected());
            ImGui.text("Font: " + loadedFontName + " (cyrillic=" + cyrillicFontLoaded + ")");
            ImGui.text("Snapshot rev: #" + snap.revision + " | Errors: " + snap.errors.size());
            ImGui.textWrapped("Mod root: " + (snap.modRoot != null ? snap.modRoot.toString() : "<unresolved>"));
        }
        ImGui.end();
    }

    private static int stateColor(QuestState state, ThemeData theme) {
        switch (state) {
            case AVAILABLE: return theme.stateAvailable;
            case COMPLETE: return theme.stateClaimable;
            case CLAIMED: return theme.stateCompleted;
            case LOCKED:
            default: return theme.stateLocked;
        }
    }

    private static int edgeColor(QuestState depState, ThemeData theme) {
        if (depState == QuestState.COMPLETE || depState == QuestState.CLAIMED) {
            return theme.edgeCompleted;
        }
        if (depState == QuestState.AVAILABLE) {
            return theme.edgeUnlocked;
        }
        return theme.edgeLocked;
    }

    private static void logOnce(String key, Throwable t) {
        if (LOGGED_ERRORS.add(key)) {
            System.err.println("[KnoxQuest] Error (" + key + "): " + t);
            t.printStackTrace(System.err);
        }
    }
}
