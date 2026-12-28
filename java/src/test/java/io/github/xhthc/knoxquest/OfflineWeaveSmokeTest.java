package io.github.xhthc.knoxquest;

import me.zed_0xff.zombie_buddy.Exposer;
import me.zed_0xff.zombie_buddy.Loader;
import me.zed_0xff.zombie_buddy.PatchEngine;
import net.bytebuddy.jar.asm.ClassReader;
import net.bytebuddy.jar.asm.ClassVisitor;
import net.bytebuddy.jar.asm.MethodVisitor;
import net.bytebuddy.jar.asm.Opcodes;
import se.krka.kahlua.vm.JavaFunction;
import se.krka.kahlua.vm.KahluaTable;
import zombie.Lua.LuaManager;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.ProtectionDomain;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Real offline ZombieBuddy 2.3.4 weaving verification test.
 *
 * <p>Invokes {@link PatchEngine#applyPatches(String, ClassLoader)} against actual local
 * {@code projectzomboid.jar} and {@code ZombieBuddy.jar}, triggers bytecode transformation of
 * all target classes without running native LWJGL static initializers, and asserts:
 * <ul>
 *   <li>ZERO ByteBuddy errors, missing descriptors, or NPEs.</li>
 *   <li>Exact runtime overload weaving verified via ASM bytecode inspection of transformed classes:
 *     <ul>
 *       <li>{@code org.lwjglx.opengl.Display.update(Z)V} invokes {@code KnoxQuestOverlay.onDisplayUpdate()V}
 *           (and dead 0-arg {@code Display.update()V} is NOT woven).</li>
 *       <li>{@code zombie.input.Mouse.update()V} invokes {@code KnoxQuestOverlay.swallowGameMouse()V}.</li>
 *       <li>{@code zombie.input.KeyboardState.isKeyDown(I)Z} invokes {@code KnoxQuestOverlay.shouldSwallowKey(IZ)Z}.</li>
 *     </ul>
 *   </li>
 * </ul>
 */
public final class OfflineWeaveSmokeTest {
    private static final String OVERLAY_INTERNAL = "io/github/xhthc/knoxquest/ui/KnoxQuestOverlay";
    private static final String[] EXPECTED_TARGETS = {
            "org.lwjglx.opengl.Display",
            "zombie.input.Mouse",
            "zombie.input.KeyboardState",
            "zombie.ui.UIManager"
    };

    private OfflineWeaveSmokeTest() {
    }

    public static void main(String[] args) throws Exception {
        if (!"KnoxQuest".equals(KnoxQuestMarker.MOD_ID)) {
            throw new AssertionError("Unexpected MOD_ID: " + KnoxQuestMarker.MOD_ID);
        }

        Instrumentation inst = TestAgent.INSTRUMENTATION;
        if (inst == null) {
            throw new IllegalStateException(
                    "TestAgent.INSTRUMENTATION is null — launch with -javaagent:java/build/test-agent.jar");
        }

        // Inject real Instrumentation and verbose logging into ZombieBuddy Loader
        Field instField = Loader.class.getDeclaredField("g_instrumentation");
        instField.setAccessible(true);
        instField.set(null, inst);

        Field verbField = Loader.class.getDeclaredField("g_verbosity");
        verbField.setAccessible(true);
        verbField.setInt(null, 1);

        ClassLoader cl = OfflineWeaveSmokeTest.class.getClassLoader();
        List<Class<?>> patches = PatchEngine.collectPatches(KnoxQuestMarker.PACKAGE_NAME, cl);
        System.out.println("[INFO] Discovered " + patches.size() + " @Patch class(es) in " + KnoxQuestMarker.PACKAGE_NAME);
        for (Class<?> p : patches) {
            System.out.println("  - " + p.getName());
        }
        if (patches.size() != EXPECTED_TARGETS.length) {
            throw new AssertionError("Unexpected @Patch count: " + patches.size());
        }

        // Capture stdout/stderr during applyPatches + class loading to verify zero ByteBuddy errors
        PrintStream origOut = System.out;
        PrintStream origErr = System.err;
        ByteArrayOutputStream cap = new ByteArrayOutputStream();
        PrintStream teeOut = new PrintStream(new TeeOutputStream(origOut, cap), true, StandardCharsets.UTF_8);
        PrintStream teeErr = new PrintStream(new TeeOutputStream(origErr, cap), true, StandardCharsets.UTF_8);

        // Read-only capturing transformer registered AFTER ZombieBuddy to inspect woven bytecode
        Map<String, byte[]> wovenBytes = new ConcurrentHashMap<>();
        ClassFileTransformer spy = new ClassFileTransformer() {
            @Override
            public byte[] transform(
                    ClassLoader loader,
                    String className,
                    Class<?> classBeingRedefined,
                    ProtectionDomain protectionDomain,
                    byte[] classfileBuffer) {
                if (className != null && classfileBuffer != null && isTrackedTarget(className)) {
                    wovenBytes.put(className, classfileBuffer.clone());
                }
                return null;
            }
        };

        System.setOut(teeOut);
        System.setErr(teeErr);
        try {
            PatchEngine.applyPatches(KnoxQuestMarker.PACKAGE_NAME, cl);
            // Must use canRetransform=true so JVM runs spy AFTER ByteBuddy's retransformation-capable transformer
            inst.addTransformer(spy, true);

            // Force bytecode loading & transformation of every target class (initialize=false avoids LWJGL natives)
            for (String target : EXPECTED_TARGETS) {
                Class<?> loaded = Class.forName(target, false, cl);
                if (loaded == null) {
                    throw new AssertionError("Failed to load target class: " + target);
                }
                System.out.println("[INFO] Loaded & transformed target: " + loaded.getName());
            }
        } finally {
            inst.removeTransformer(spy);
            teeOut.flush();
            teeErr.flush();
            System.setOut(origOut);
            System.setErr(origErr);
        }

        String log = cap.toString(StandardCharsets.UTF_8);
        String[] badTokens = {
                "[Byte Buddy] ERROR",
                "NullPointerException",
                "NoSuchMethodError",
                "IllegalStateException",
                "Failed to apply",
                "Could not find"
        };
        for (String tok : badTokens) {
            if (log.contains(tok)) {
                throw new AssertionError("Offline weaving log contains error token '" + tok + "'");
            }
        }
        for (String target : EXPECTED_TARGETS) {
            if (!log.contains("TRANSFORM " + target)) {
                throw new AssertionError("ByteBuddy did not report TRANSFORM for " + target);
            }
        }

        // Verify exact method-level overload matching on the ACTUAL woven bytecode
        verifyWovenMethod(wovenBytes, "org/lwjglx/opengl/Display", "update(Z)V",
                OVERLAY_INTERNAL + ".onDisplayUpdate()V", true);
        verifyWovenMethod(wovenBytes, "org/lwjglx/opengl/Display", "update()V",
                OVERLAY_INTERNAL + ".onDisplayUpdate()V", false);
        verifyWovenMethod(wovenBytes, "zombie/input/Mouse", "update()V",
                OVERLAY_INTERNAL + ".swallowGameMouse()V", true);
        verifyWovenMethod(wovenBytes, "zombie/input/KeyboardState", "isKeyDown(I)Z",
                OVERLAY_INTERNAL + ".shouldSwallowKey(IZ)Z", true);
        verifyWovenMethod(wovenBytes, "zombie/ui/UIManager", "isModalVisible()Z",
                OVERLAY_INTERNAL + ".needsModalCursor()Z", true);

        System.out.println("[PASS] Exact woven bytecode signatures verified:");
        System.out.println("  - org.lwjglx.opengl.Display.update(Z)V -> KnoxQuestOverlay.onDisplayUpdate()V (and update()V untouched)");
        System.out.println("  - zombie.input.Mouse.update()V -> KnoxQuestOverlay.swallowGameMouse()V");
        System.out.println("  - zombie.input.KeyboardState.isKeyDown(I)Z -> KnoxQuestOverlay.shouldSwallowKey(IZ)Z");
        System.out.println("  - zombie.ui.UIManager.isModalVisible()Z -> KnoxQuestOverlay.needsModalCursor()Z");
        System.out.println("[PASS] Offline ZombieBuddy 2.3.4 weaving verified cleanly for all 4 targets (0 errors).");
        verifyEscape();
        verifyBridge();
        verifyLanguageChange();
    }

    private static void verifyLanguageChange() throws Exception {
        var ctor=zombie.core.Language.class.getDeclaredConstructor(String.class,String.class,String.class,boolean.class);
        ctor.setAccessible(true);
        var original=zombie.core.Translator.language;
        try {
            var lookup=io.github.xhthc.knoxquest.runtime.ItemLookup.current;
            zombie.core.Translator.language=ctor.newInstance("RU","Russian","UTF-8",false);
            io.github.xhthc.knoxquest.ui.KnoxQuestOverlay.swallowGameMouse();
            var refreshed=io.github.xhthc.knoxquest.runtime.ItemLookup.current;
            if (lookup==refreshed) throw new AssertionError("Stale labels after game language change");
            io.github.xhthc.knoxquest.ui.KnoxQuestOverlay.swallowGameMouse();
            if (refreshed!=io.github.xhthc.knoxquest.runtime.ItemLookup.current) throw new AssertionError("Repeated lookup reset");
            System.out.println("[PASS] Game language change invalidates item and recipe labels once");
        } finally { zombie.core.Translator.language=original; }
    }

    private static void verifyEscape() throws Exception {
        var host=io.github.xhthc.knoxquest.ui.KnoxQuestOverlay.class;
        var poll=host.getDeclaredMethod("pollEscape",boolean.class); poll.setAccessible(true);
        var state=Class.forName("zombie.input.KeyboardState");
        var keyboard=state.getConstructor().newInstance();
        var keys=new boolean[256]; var field=state.getDeclaredField("keyDownStates");
        field.setAccessible(true); field.set(keyboard,keys);
        var down=state.getMethod("isKeyDown",int.class);
        int esc=org.lwjglx.input.Keyboard.KEY_ESCAPE;
        host.getMethod("setOpen",boolean.class).invoke(null,true); poll.invoke(null,true);
        if ((boolean)host.getMethod("isOpen").invoke(null)) throw new AssertionError("Escape did not close the book");
        down.invoke(keyboard,esc); // Game thread can still be reading the previous poll.
        keys[esc]=keys[28]=true;
        if ((boolean)down.invoke(keyboard,esc) || (boolean)down.invoke(keyboard,esc) || !(boolean)down.invoke(keyboard,28))
            throw new AssertionError("Held Escape leaked or blocked Return");
        poll.invoke(null,false);
        keys[esc]=false; down.invoke(keyboard,esc); keys[esc]=true;
        if (!(boolean)down.invoke(keyboard,esc)) throw new AssertionError("New Escape press lost");
        System.out.println("[PASS] Woven KeyboardState: held Escape, independent Return, release and new press");
    }

    private static void verifyBridge() {
        LuaManager.env = LuaManager.platform.newTable();
        LuaManager.exposer = new LuaManager.Exposer(LuaManager.converterManager, LuaManager.platform, LuaManager.env);
        // applyPatches already queued the annotated classes. Replay the game's registration callback.
        Exposer.afterExposeAll();
        if (!(LuaManager.env.rawget("KnoxQuestBridge") instanceof KahluaTable bridge)) {
            throw new AssertionError("KnoxQuestBridge missing from Lua globals after ZombieBuddy registration");
        }
        for (String method : List.of("pollIntent", "receive", "isOverlayOpen", "pollLoot", "receiveLoot")) {
            if (!(bridge.rawget(method) instanceof JavaFunction)) throw new AssertionError("Missing bridge method: " + method);
        }
        var luaMeta = KnoxQuestBridge.class.getAnnotation(Exposer.LuaClass.class);
        if (luaMeta == null || !luaMeta.name().isEmpty()) throw new AssertionError("Use @Exposer.LuaClass without an alias");
        System.out.println("[PASS] ZombieBuddy registered global KnoxQuestBridge with pollIntent, receive, isOverlayOpen, pollLoot and receiveLoot");
    }

    private static boolean isTrackedTarget(String internalName) {
        for (String t : EXPECTED_TARGETS) {
            if (t.replace('.', '/').equals(internalName)) {
                return true;
            }
        }
        return false;
    }

    private static void verifyWovenMethod(
            Map<String, byte[]> wovenBytes,
            String internalClassName,
            String methodSig,
            String expectedCall,
            boolean mustBePresent) {
        byte[] bytes = wovenBytes.get(internalClassName);
        if (bytes == null) {
            throw new AssertionError("Did not capture woven bytecode for " + internalClassName);
        }
        Map<String, Set<String>> callsByMethod = extractMethodCalls(bytes);
        Set<String> calls = callsByMethod.get(methodSig);
        if (calls == null) {
            throw new AssertionError("Expected method " + internalClassName + "." + methodSig
                    + " not found in woven class. Declared: " + callsByMethod.keySet());
        }
        boolean found = calls.contains(expectedCall);
        if (mustBePresent && !found) {
            throw new AssertionError("Woven method " + internalClassName + "." + methodSig
                    + " did NOT invoke " + expectedCall + " (calls=" + calls + ")");
        }
        if (!mustBePresent && found) {
            throw new AssertionError("Overload " + internalClassName + "." + methodSig
                    + " unexpectedly invoked " + expectedCall + " (strictMatch overload leak)");
        }
    }

    private static Map<String, Set<String>> extractMethodCalls(byte[] classBytes) {
        Map<String, Set<String>> result = new HashMap<>();
        ClassReader reader = new ClassReader(classBytes);
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String sig, String[] ex) {
                Set<String> calls = new HashSet<>();
                result.put(name + descriptor, calls);
                return new MethodVisitor(Opcodes.ASM9) {
                    @Override
                    public void visitMethodInsn(int opcode, String owner, String mName, String mDesc, boolean itf) {
                        calls.add(owner + "." + mName + mDesc);
                    }
                };
            }
        }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        return result;
    }

    private static final class TeeOutputStream extends java.io.OutputStream {
        private final java.io.OutputStream a;
        private final java.io.OutputStream b;

        TeeOutputStream(java.io.OutputStream a, java.io.OutputStream b) {
            this.a = a;
            this.b = b;
        }

        @Override
        public void write(int val) throws java.io.IOException {
            a.write(val);
            b.write(val);
        }

        @Override
        public void write(byte[] buf, int off, int len) throws java.io.IOException {
            a.write(buf, off, len);
            b.write(buf, off, len);
        }

        @Override
        public void flush() throws java.io.IOException {
            a.flush();
            b.flush();
        }
    }
}
