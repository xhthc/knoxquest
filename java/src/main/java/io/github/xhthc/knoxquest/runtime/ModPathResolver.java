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
    public record ModSnapshot(Path modRoot, Set<String> mods, Map<String, Path> roots, Path cacheDir) {}
    private static volatile ModSnapshot snapshot;

    private ModPathResolver() {
    }

    public static ModSnapshot cachedSnapshot() {
        return snapshot;
    }

    /** Call on MainThread so RenderThread never queries ZomboidFileSystem or ChooseGameInfo directly. */
    public static ModSnapshot refreshSnapshot() {
        Path modRoot = resolveModRoot();
        Set<String> mods = activeMods();
        Map<String, Path> roots = Map.copyOf(activeRoots(mods));
        Path cacheDir = null;
        try {
            if (ZomboidFileSystem.instance != null) {
                String dir = ZomboidFileSystem.instance.getCacheDir();
                if (dir != null && !dir.isBlank()) cacheDir = Path.of(dir);
            }
        } catch (Throwable ignored) {
        }
        ModSnapshot next = new ModSnapshot(modRoot, mods, roots, cacheDir);
        snapshot = next;
        return next;
    }

    public static Path toPath(URL url) {
        if (url == null) return null;
        try {
            return Paths.get(url.toURI());
        } catch (Exception unescaped) {
            try {
                return Paths.get(new URI(url.getProtocol(), url.getUserInfo(), url.getHost(),
                        url.getPort(), url.getPath(), url.getQuery(), url.getRef()));
            } catch (Exception fallback) {
                if ("file".equalsIgnoreCase(url.getProtocol())) {
                    String raw = url.getPath();
                    if (raw != null && raw.length() >= 3 && raw.charAt(0) == '/' && raw.charAt(2) == ':') {
                        raw = raw.substring(1);
                    }
                    if (raw != null && !raw.isBlank()) {
                        return Paths.get(raw);
                    }
                }
                return null;
            }
        }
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
                Path jarPath = toPath(url);
                if (jarPath != null) {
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
