package io.github.xhthc.knoxquest;

import me.zed_0xff.zombie_buddy.Exposer;
import me.zed_0xff.zombie_buddy.Loader;
import me.zed_0xff.zombie_buddy.PatchEngine;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Real offline ZombieBuddy 2.3.4 weaving verification test.
 *
 * <p>Invokes {@link PatchEngine#applyPatches(String, ClassLoader)} against actual local
 * {@code projectzomboid.jar} and {@code ZombieBuddy.jar}, triggers bytecode transformation of
 * all target classes without running native LWJGL static initializers, and asserts ZERO ByteBuddy
 * errors, missing descriptors, or NPEs.
 */
public final class OfflineWeaveSmokeTest {
    private static final String[] EXPECTED_TARGETS = {
            "org.lwjglx.opengl.Display",
            "zombie.input.Mouse",
            "zombie.input.KeyboardState"
    };

    private OfflineWeaveSmokeTest() {
    }

    public static void main(String[] args) throws Exception {
        if (!"KnoxQuest".equals(KnoxQuestMarker.MOD_ID)) {
            throw new AssertionError("Unexpected MOD_ID: " + KnoxQuestMarker.MOD_ID);
        }

        // Verify @Exposer.LuaClass metadata on KnoxQuestBridge
        Exposer.LuaClass luaMeta = KnoxQuestBridge.class.getAnnotation(Exposer.LuaClass.class);
        if (luaMeta == null || !"KnoxQuestBridge".equals(luaMeta.name())) {
            throw new AssertionError("KnoxQuestBridge missing @Exposer.LuaClass(name=\"KnoxQuestBridge\")");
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
        if (patches.size() != 3) {
            throw new AssertionError("Expected 3 @Patch classes, found " + patches.size());
        }

        // Capture stdout/stderr during applyPatches + class loading to verify zero ByteBuddy errors
        PrintStream origOut = System.out;
        PrintStream origErr = System.err;
        ByteArrayOutputStream cap = new ByteArrayOutputStream();
        PrintStream teeOut = new PrintStream(new TeeOutputStream(origOut, cap), true, StandardCharsets.UTF_8);
        PrintStream teeErr = new PrintStream(new TeeOutputStream(origErr, cap), true, StandardCharsets.UTF_8);

        System.setOut(teeOut);
        System.setErr(teeErr);
        try {
            PatchEngine.applyPatches(KnoxQuestMarker.PACKAGE_NAME, cl);

            // Force bytecode loading & transformation of every target class (initialize=false avoids LWJGL natives)
            for (String target : EXPECTED_TARGETS) {
                Class<?> loaded = Class.forName(target, false, cl);
                if (loaded == null) {
                    throw new AssertionError("Failed to load target class: " + target);
                }
                System.out.println("[INFO] Loaded & transformed target: " + loaded.getName());
            }
        } finally {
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

        System.out.println("[PASS] Offline ZombieBuddy 2.3.4 weaving verified cleanly for all 3 targets (0 errors).");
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
