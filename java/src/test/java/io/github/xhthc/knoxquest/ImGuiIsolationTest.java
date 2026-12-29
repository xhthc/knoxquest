package io.github.xhthc.knoxquest;

import imgui.ImGui;
import imgui.gl3.ImGuiImplGl3;
import imgui.internal.ImGuiContext;
import io.github.xhthc.knoxquest.ui.KnoxQuestOverlay;
import org.lwjgl.opengl.GL;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.Set;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.glIsTexture;

/** Exercises the packaged host using B42's actual JNI and GL3 renderer, without starting PZ. */
public final class ImGuiIsolationTest {
    private record FontState(long atlas, long font, int texture) {
        static FontState read() {
            var atlas = ImGui.getIO().getFonts();
            return new FontState(atlas.ptr, ImGui.getFont().ptr, atlas.getTexID());
        }
    }

    private static final class MockViewpoint {
        private final ImGuiImplGl3 backend = new ImGuiImplGl3();
        private ImGuiContext context;
        private ImGuiContext owned;

        void init() {
            var previous = new ImGuiContext(ImGui.getCurrentContext().ptr);
            try {
                // Viewpoint 0.1.7.2 keeps the wrapper returned by createContext().
                context = ImGui.createContext();
                owned = new ImGuiContext(context.ptr);
                ImGui.setCurrentContext(context);
                var io = ImGui.getIO();
                io.setIniFilename(null);
                io.setFontDefault(io.getFonts().addFontDefault());
                backend.init("#version 130");
            } finally {
                ImGui.setCurrentContext(previous);
            }
        }

        void draw(FontState expected) {
            var previous = ImGui.getCurrentContext();
            long pointer = previous.ptr;
            try {
                ImGui.setCurrentContext(context);
                var io = ImGui.getIO();
                io.setDisplaySize(640, 480);
                ImGui.newFrame();
                check(expected.equals(FontState.read()), "MockViewpoint changed font while drawing");
                ImGui.getForegroundDrawList().addText(20, 20, -1, "MockViewpoint settings");
                ImGui.render();
                var data = ImGui.getDrawData();
                try { backend.renderDrawData(data); }
                finally { ImGui.freeDrawData(data); }
            } finally {
                previous.ptr = pointer;
                ImGui.setCurrentContext(previous);
            }
        }
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    private static long current() { return ImGui.getCurrentContext().ptr; }

    private static void hotkeys() throws Exception {
        var host=KnoxQuestOverlay.class;
        var code=host.getDeclaredMethod("toggleCode",String.class); code.setAccessible(true);
        var poll=host.getDeclaredMethod("pollToggle",boolean.class); poll.setAccessible(true);
        var keys=io.github.xhthc.knoxquest.core.ClientPrefs.TOGGLE_KEYS;
        int[] expected={GLFW_KEY_F9,GLFW_KEY_K,GLFW_KEY_J,GLFW_KEY_F8,GLFW_KEY_HOME};
        for (int i=0;i<keys.size();i++) check((int)code.invoke(null,keys.get(i))==expected[i],"Wrong key: "+keys.get(i));
        var type=zombie.ui.UITextEntryInterface.class;
        var entry=(zombie.ui.UITextEntryInterface)java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),
                new Class<?>[]{type},(proxy,method,args)->true);
        try {
            zombie.core.Core.currentTextEntryBox=entry;
            KnoxQuestOverlay.swallowGameMouse(); // Publish the MainThread text focus before polling RenderThread hotkeys.
            poll.invoke(null,true);
            check(!KnoxQuestOverlay.isOpen(),"Opened while typing");
            KnoxQuestOverlay.setOpen(true);
            check(!KnoxQuestOverlay.shouldSwallowInput(),"Blocked game text entry");
            zombie.input.Mouse.buttonDownStates=new boolean[]{true};
            zombie.input.Mouse.wheelDelta=1;
            KnoxQuestOverlay.swallowGameMouse();
            check(!zombie.input.Mouse.buttonDownStates[0] && zombie.input.Mouse.wheelDelta==0,"Mouse reached both UIs");
        } finally {
            zombie.core.Core.currentTextEntryBox=null;
            KnoxQuestOverlay.setOpen(false);
            KnoxQuestOverlay.swallowGameMouse();
        }
        poll.invoke(null,true); check(!KnoxQuestOverlay.isOpen(),"Held toggle after focus loss");
        poll.invoke(null,false); poll.invoke(null,true); check(KnoxQuestOverlay.isOpen(),"Fresh toggle ignored");
        poll.invoke(null,false); KnoxQuestOverlay.setOpen(false);
        var allowed=host.getDeclaredField("allowed"); allowed.setAccessible(true);
        KnoxQuestOverlay.setOpen(true); allowed.setBoolean(null,false);
        poll.invoke(null,false); check(!KnoxQuestOverlay.isOpen(),"Menu preference did not close the book");
        poll.invoke(null,true); check(!KnoxQuestOverlay.isOpen(),"Opened with preview disabled");
        allowed.setBoolean(null,true); poll.invoke(null,true);
        check(!KnoxQuestOverlay.isOpen(),"Held toggle crossed the menu boundary");
        poll.invoke(null,false);
        System.out.println("[PASS] Five GLFW keys, text focus and held-key release");
    }

    private static FontState state(ImGuiContext context) {
        var previous = new ImGuiContext(current());
        try {
            ImGui.setCurrentContext(context);
            var io = ImGui.getIO();
            io.setDisplaySize(640, 480);
            ImGui.newFrame();
            var font = FontState.read();
            ImGui.endFrame();
            check(font.atlas != 0 && font.font != 0 && font.texture != 0 && glIsTexture(font.texture),
                    "Missing atlas, default font or GL texture");
            return font;
        } finally { ImGui.setCurrentContext(previous); }
    }

    public static void main(String[] args) throws Exception {
        boolean viewpointFirst = args[1].equals("viewpoint-first");
        check(glfwInit(), "GLFW init failed");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        long window = glfwCreateWindow(640, 480, "KnoxQuest ImGui isolation", 0, 0);
        check(window != 0, "GLFW window creation failed");
        try {
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            check(KnoxQuestOverlay.STORE.reloadFromDisk(Path.of(args[0]), Set.of()).errors().isEmpty(), "Pack load failed");
            hotkeys();
            Method init = KnoxQuestOverlay.class.getDeclaredMethod("initHost", long.class);
            Method draw = KnoxQuestOverlay.class.getDeclaredMethod("renderIsolatedFrame", long.class, boolean.class);
            var hostContext = KnoxQuestOverlay.class.getDeclaredField("context");
            init.setAccessible(true);
            draw.setAccessible(true);
            hostContext.setAccessible(true);
            var mock = new MockViewpoint();
            long previous = current();
            check(previous == 0, "Expected no current ImGui context");
            FontState mockFont = null;
            if (viewpointFirst) {
                mock.init();
                check(current() == previous, "MockViewpoint init did not restore context");
                ImGui.setCurrentContext(mock.owned);
                previous = current();
                mockFont = state(mock.owned);
            }
            init.invoke(null, window);
            check(!viewpointFirst || mock.context.ptr == mock.owned.ptr, "KnoxQuest init overwrote Viewpoint's retained JNI wrapper");
            check(current() == previous, "KnoxQuest init did not restore context");
            var knox = (ImGuiContext) hostContext.get(null);
            check(knox.ptr != 0, "KnoxQuest lost its context");
            var knoxFont = state(knox);
            if (!viewpointFirst) {
                mock.init();
                check(current() == previous, "MockViewpoint init did not restore context");
                ImGui.setCurrentContext(mock.owned);
                previous = current();
                mockFont = state(mock.owned);
            }
            check(knox.ptr != mock.owned.ptr, "Context pointer shared");
            check(knoxFont.atlas != mockFont.atlas && knoxFont.font != mockFont.font && knoxFont.texture != mockFont.texture,
                    "Atlas, default font or font texture shared");
            for (int i = 0; i < 2; i++) {
                draw.invoke(null, window, i == 0);
                check(mock.context.ptr == mock.owned.ptr && current() == previous, "KnoxQuest draw did not restore Viewpoint");
                check(knoxFont.equals(state(knox)), "KnoxQuest font state changed");
                mock.draw(mockFont);
                check(current() == previous, "MockViewpoint draw did not restore context");
                check(mockFont.equals(state(mock.owned)), "MockViewpoint lost its font state");
            }
            ImGui.setCurrentContext(new ImGuiContext(0));
            draw.invoke(null, window, false);
            check(current() == 0, "KnoxQuest draw did not restore a null native context");
            if (!viewpointFirst) {
                ImGui.setCurrentContext(knox);
                try { io.github.xhthc.knoxquest.ui.ItemInspectorTest.run(Path.of(args[0])); }
                finally { ImGui.setCurrentContext(new ImGuiContext(0)); }
            }
            System.out.printf("[PASS] Native ImGui isolation (%s): distinct contexts, atlases, default fonts and textures %d/%d; context restored%n",
                    args[1], knoxFont.texture, mockFont.texture);
        } finally {
            glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
