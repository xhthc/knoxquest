package io.github.xhthc.knoxquest.core;

import java.io.IOException;
import java.nio.file.*;

/** Fractions of the free viewport keep the panel on-screen after a resolution change. */
public record HudPrefs(float x, float y, boolean enabled) {
    public static final HudPrefs DEFAULT = new HudPrefs(.98f,.23f,true);

    public static HudPrefs load(Path file) {
        try {
            var m = MiniJson.parseObject(Files.readString(file));
            float x = ((Number)m.get("x")).floatValue(), y = ((Number)m.get("y")).floatValue();
            if (x>=0 && x<=1 && y>=0 && y<=1) return new HudPrefs(x,y,(boolean)m.get("enabled"));
        } catch (IOException | RuntimeException ignored) {
            // Missing or malformed preferences must not block opening the book.
        }
        return DEFAULT;
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(),"hud-",".tmp");
        try {
            Files.writeString(tmp,"{\"x\":"+x+",\"y\":"+y+",\"enabled\":"+enabled+"}\n");
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
