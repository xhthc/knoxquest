package io.github.xhthc.knoxquest.runtime;

import io.github.xhthc.knoxquest.KnoxQuestMarker;
import zombie.ZomboidFileSystem;

import java.net.URI;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.Set;
import java.util.Map;
import java.util.HashMap;

/**
 * Resolves the KnoxQuest Build 42 mod root directory containing {@code media/data/}
 * without hardcoding user or Steam paths.
 */
public final class ModPathResolver {
    private ModPathResolver() {
    }

    public static Set<String> activeMods() {
        try {
            return Set.copyOf(ZomboidFileSystem.instance.getModIDs());
        } catch (Throwable unavailable) {
            return Set.of();
        }
    }

    public static Map<String,Path> activeRoots(Set<String> mods) {
        var roots=new HashMap<String,Path>();
        for (String id:mods) {
            try {
                var mod=zombie.gameStates.ChooseGameInfo.getModDetails(id);
                if (mod!=null && mod.getVersionDir()!=null) roots.put(id,Path.of(mod.getVersionDir()));
            } catch (RuntimeException ex) { System.err.println("[KnoxQuest] Cannot resolve active mod: "+id); }
        }
        return roots;
    }

    public static Path resolveModRoot() {
        // 1. Explicit override (useful for offline tests or custom setups)
        String prop = System.getProperty("knoxquest.mod.dir");
        if (prop != null && !prop.isEmpty()) {
            Path candidate = normalizeToVersionRoot(Paths.get(prop));
            if (candidate != null) {
                return candidate;
            }
        }

        // 2. ZomboidFileSystem lookup by Mod ID
        try {
            if (ZomboidFileSystem.instance != null) {
                String modDir = ZomboidFileSystem.instance.getModDir(KnoxQuestMarker.MOD_ID);
                if (modDir != null && !modDir.isEmpty()) {
                    Path candidate = normalizeToVersionRoot(Paths.get(modDir));
                    if (candidate != null) {
                        return candidate;
                    }
                }
            }
        } catch (Throwable ignored) {
            // Fall through to CodeSource lookup when running before ZFS init or offline.
        }

        // 3. Deterministic CodeSource fallback: .../42/media/java/client/KnoxQuest_Client.jar -> .../42/
        try {
            CodeSource cs = KnoxQuestMarker.class.getProtectionDomain().getCodeSource();
            if (cs != null) {
                URL url = cs.getLocation();
                if (url != null) {
                    Path jarPath = Paths.get(URI.create(url.toURI().toString()));
                    Path dir = Files.isRegularFile(jarPath) ? jarPath.getParent() : jarPath;
                    // Walk up up to 6 levels looking for media/data/theme.json
                    for (int i = 0; i < 6 && dir != null; i++) {
                        Path candidate = normalizeToVersionRoot(dir);
                        if (candidate != null) {
                            return candidate;
                        }
                        dir = dir.getParent();
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        return null;
    }

    private static Path normalizeToVersionRoot(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return null;
        }
        if (Files.isDirectory(dir.resolve("media").resolve("data"))) {
            return dir;
        }
        Path v42 = dir.resolve("42");
        if (Files.isDirectory(v42.resolve("media").resolve("data"))) {
            return v42;
        }
        Path mod42 = dir.resolve("mod").resolve("42");
        if (Files.isDirectory(mod42.resolve("media").resolve("data"))) {
            return mod42;
        }
        return null;
    }
}
