package io.github.xhthc.knoxquest;

import java.lang.instrument.Instrumentation;

/**
 * Minimal JVM premain agent used strictly by {@link OfflineWeaveSmokeTest} to supply a real
 * {@link Instrumentation} instance to ZombieBuddy's {@code PatchEngine.applyPatches} offline.
 */
public final class TestAgent {
    public static volatile Instrumentation INSTRUMENTATION;

    private TestAgent() {
    }

    public static void premain(String args, Instrumentation inst) {
        INSTRUMENTATION = inst;
    }
}
