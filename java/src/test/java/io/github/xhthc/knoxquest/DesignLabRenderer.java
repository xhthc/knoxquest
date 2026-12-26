package io.github.xhthc.knoxquest;

import imgui.ImDrawList;
import imgui.ImFont;
import imgui.ImFontConfig;
import imgui.ImGui;
import imgui.gl3.ImGuiImplGl3;
import org.lwjgl.opengl.GL;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL30.*;

/** Offline studies. Pass the PZ installation and optionally a UTF-8 properties file keyed by English copy. */
public final class DesignLabRenderer {
    private static final Path OUT = Path.of("build/design_lab");
    private static final Properties labels = new Properties();
    private static String tr(String english) { return labels.getProperty(english, english); }
    private static final int W = 1920, H = 1080;
    private enum Style { CLASSIC, MANUAL, HARDWARE, INVENTORY }
    private enum State { DONE, OPEN, READY, LOCKED }
    private record Node(int x, int y, String icon, String name, State state) {}
    private static final List<Node> NODES = List.of(
        new Node(520, 548, "Toolbox", "Starter kit", State.DONE),
        new Node(820, 298, "Axe", "Axe", State.DONE),
        new Node(820, 548, "Hammer", "Hammer", State.DONE),
        new Node(820, 798, "Screwdriver", "Screwdriver", State.OPEN),
        new Node(1120, 298, "Plank", "Spare planks", State.OPEN),
        new Node(1120, 548, "NailsBox", "Spare fasteners", State.READY),
        new Node(1120, 798, "Doorhinge", "Door hinges", State.LOCKED),
        new Node(1420, 298, "Build_FenceWood", "Fence", State.LOCKED),
        new Node(1420, 548, "Build_BarricadeWindow_Plank", "Board the windows", State.LOCKED),
        new Node(1420, 798, "Build_DoorWood", "New door", State.LOCKED),
        new Node(1720, 548, "Padlock", "Lock up", State.LOCKED));
    private static final String[] CHAPTER_ICONS = {"Notebook", "FirstAid", "WaterBottle_Full", "Hammer",
        "HandShovel", "Tent1_Open", "CarKey", "FishingRod", "RadioRed"};
    private static final String[] TASKS = {"Nails", "Screws", "Woodglue"};
    private static final String[] CHOICES = {"Rope", "DuctTape", "Hacksaw"};
    private static final Map<String, Sprite> ICONS = new HashMap<>();
    private record Sprite(int id, int width, int height) {}

    private static String string(ByteBuffer data) {
        byte[] bytes = new byte[data.getInt()];
        data.get(bytes);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    // PZPK v1 stores trimmed rectangles, offsets and original sizes, then one length-prefixed PNG per page.
    private static void loadIcons(Path pack, Set<String> wanted) throws IOException {
        var buffer = ByteBuffer.wrap(Files.readAllBytes(pack)).order(ByteOrder.LITTLE_ENDIAN);
        if (buffer.getInt() != 0x4b505a50 || buffer.getInt() != 1) throw new IOException("Expected PZPK v1");
        record Rect(String name, int x, int y, int w, int h) {}
        for (int pages = buffer.getInt(); pages > 0; pages--) {
            string(buffer);
            int count = buffer.getInt();
            buffer.getInt();
            var rects = new java.util.ArrayList<Rect>();
            for (int i = 0; i < count; i++) {
                String key = string(buffer).replaceFirst("^Item_", "");
                if (wanted.contains(key)) {
                    var box = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN);
                    rects.add(new Rect(key, box.getInt(), box.getInt(), box.getInt(), box.getInt()));
                }
                buffer.position(buffer.position() + 32);
            }
            int length = buffer.getInt();
            if (!rects.isEmpty()) {
                var page = ImageIO.read(new ByteArrayInputStream(buffer.array(), buffer.position(), length));
                for (Rect r : rects) {
                    var rgba = ByteBuffer.allocateDirect(r.w * r.h * 4);
                    boolean locked = NODES.stream().anyMatch(n -> n.icon.equals(r.name) && n.state == State.LOCKED);
                    for (int y = 0; y < r.h; y++) for (int x = 0; x < r.w; x++) {
                        int pixel = page.getRGB(r.x + x, r.y + y);
                        // Keep the dark wood grain legible on charcoal. Only locked nodes use these five sprites.
                        if (locked) {
                            int grey = 108 + ((pixel >> 16 & 255) + (pixel >> 8 & 255) + (pixel & 255)) / 6;
                            pixel = (pixel & 0xff000000) | grey * 0x010101;
                        }
                        rgba.putInt(Integer.rotateLeft(pixel, 8));
                    }
                    int id = glGenTextures();
                    glBindTexture(GL_TEXTURE_2D, id);
                    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
                    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
                    glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA, r.w, r.h, 0, GL_RGBA, GL_UNSIGNED_BYTE, rgba.flip());
                    ICONS.put(r.name, new Sprite(id, r.w, r.h));
                }
            }
            buffer.position(buffer.position() + length);
        }
    }

    private final Style style;
    private final int canvas, panel, raised, well, ink, muted, rule, accent, green, wire;
    private final int rail, railInk, railMuted, railAccent, railRule, radius;
    private final ImFont small, body, bold, heading, title;
    private ImDrawList draw;

    private ImFont font(String file, int size) throws IOException {
        Path path = OUT.resolve("fonts/" + file + ".ttf");
        if (!Files.isRegularFile(path)) throw new IOException("Missing " + path);
        var config = new ImFontConfig();
        config.setOversampleH(3);
        config.setOversampleV(2);
        config.setPixelSnapH(true);
        var atlas = ImGui.getIO().getFonts();
        var result = atlas.addFontFromFileTTF(path.toString(), size, config, atlas.getGlyphRangesCyrillic());
        config.destroy();
        return result;
    }

    private DesignLabRenderer(Style style) throws IOException {
        this.style = style;
        boolean paper = style == Style.MANUAL, tactical = style == Style.HARDWARE;
        switch (style) {
            case CLASSIC -> {
                canvas = 0x1b1d20; panel = 0x26292d; raised = 0x34383d; well = 0x141619;
                ink = 0xf6f3eb; muted = 0xb9bcbf; rule = 0x4a4e52; accent = 0xffcb69; green = 0x9aca9e; wire = 0x81868c;
            }
            case MANUAL -> {
                canvas = 0xeee4cd; panel = 0xf7eed9; raised = 0xe9ddc3; well = 0xe4d4b7;
                ink = 0x30271f; muted = 0x685c4d; rule = 0xb6a588; accent = 0x913b14; green = 0x356341; wire = 0x74654f;
            }
            case HARDWARE -> {
                canvas = 0x18232e; panel = 0x202e3a; raised = 0x2d3f4e; well = 0x0f1922;
                ink = 0xf2f6f7; muted = 0xb5c5d2; rule = 0x465b6b; accent = 0xffb345; green = 0x94cba4; wire = 0x8097a8;
            }
            case INVENTORY -> {
                canvas = 0x101112; panel = 0x1c1d1f; raised = 0x303133; well = 0x0c0d0e;
                ink = 0xeeeeec; muted = 0xb7b8b8; rule = 0x414244; accent = 0xeca46e; green = 0x9bc39a; wire = 0x797b7c;
            }
            default -> throw new AssertionError(style);
        }
        radius = style == Style.CLASSIC ? 2 : 0;
        rail = paper ? 0x30251e : panel;
        railInk = paper ? 0xf7ecd6 : ink;
        railMuted = paper ? 0xd2c1a8 : muted;
        railAccent = paper ? 0xffb47c : accent;
        railRule = paper ? 0x665342 : rule;
        String regular = switch (style) {
            case CLASSIC -> "FiraSans-Regular";
            case HARDWARE -> "IBMPlexSans-Regular";
            default -> "PT_Sans-Web-Regular";
        };
        String heavy = regular.replace("Regular", tactical ? "SemiBold" : "Bold");
        String display = paper ? "PT_Serif-Web-Bold" : tactical ? "PT_Sans-Narrow-Web-Bold" : heavy;
        small = font(regular, 20);
        body = font(regular, 24);
        bold = font(heavy, 23);
        heading = font(display, tactical ? 34 : 31);
        title = font(display, tactical ? 46 : 42);
        if (!ImGui.getIO().getFonts().build()) throw new IllegalStateException("Font atlas");
        for (var face : List.of(small, body, bold, heading, title)) {
            for (int c = 0x401; c <= 0x451; c++) {
                if ((c == 0x401 || c == 0x451 || c >= 0x410 && c <= 0x44f) && face.findGlyphNoFallback(c).isNotValidPtr())
                    throw new AssertionError("Missing Russian glyph: " + c);
            }
            if (tactical) for (int n = '1'; n <= '9'; n++) {
                if (face.getCharAdvance(n) != face.getCharAdvance('0')) throw new AssertionError("Non-tabular figures");
            }
        }
    }

    private static int color(int rgb) { return Integer.reverseBytes(rgb << 8 | 255); }
    private void fill(int x, int y, int w, int h, int rgb) {
        draw.addRectFilled(x, y, x + w, y + h, color(rgb));
    }
    private void line(int x, int y, int u, int v, int rgb, int weight) {
        draw.addLine(x, y, u, v, color(rgb), weight);
    }
    private void frame(int x, int y, int w, int h, int bg, int edge, int weight) {
        draw.addRectFilled(x, y, x + w, y + h, color(bg), radius);
        draw.addRect(x, y, x + w, y + h, color(edge), radius, 0, weight);
    }
    private static int width(ImFont face, String text) {
        return Math.round(face.calcTextSizeAX(face.getFontSize(), Float.MAX_VALUE, 0, text));
    }
    private void text(ImFont face, int x, int y, int rgb, String text) {
        if (x < 0 || x + width(face, text) > W) throw new AssertionError("Outside viewport: " + text);
        draw.addText(face, face.getFontSize(), x, y - (int) face.getFontSize() / 2, color(rgb), text);
    }
    private void right(ImFont font, int x, int y, int rgb, String s) {
        text(font, x - width(font, s), y, rgb, s);
    }
    private void head(int x, int y, int rgb, String s) {
        text(heading, x, y, rgb, style == Style.HARDWARE ? s.toUpperCase(java.util.Locale.ROOT) : s);
    }
    private void icon(String name, int x, int y, int size, boolean locked) {
        Sprite s = ICONS.get(name);
        float scale = size / (float) Math.max(s.width, s.height);
        int w = Math.round(s.width * scale), h = Math.round(s.height * scale);
        draw.addImage(s.id, x - w / 2, y - h / 2, x - w / 2 + w, y - h / 2 + h,
            0, 0, 1, 1, locked && style == Style.MANUAL ? 0xff767c80 : 0xffffffff);
    }
    private void chevron(int x, int y, int dir, int rgb) {
        line(x - dir * 4, y - 7, x + dir * 3, y, rgb, 2);
        line(x + dir * 3, y, x - dir * 4, y + 7, rgb, 2);
    }
    private void close(int x, int y, int rgb) {
        line(x - 7, y - 7, x + 7, y + 7, rgb, 2);
        line(x - 7, y + 7, x + 7, y - 7, rgb, 2);
    }
    private void mark(int x, int y, State state, int rgb) {
        switch (state) {
            case DONE -> {
                line(x - 8, y, x - 3, y + 5, rgb, 2);
                line(x - 3, y + 5, x + 8, y - 6, rgb, 2);
            }
            case OPEN -> chevron(x, y, 1, rgb);
            case LOCKED -> {
                draw.addCircle(x, y - 3, 5, color(rgb), 20, 2);
                fill(x - 7, y - 2, 15, 11, rgb);
                fill(x, y + 1, 2, 4, canvas);
            }
            case READY -> {
                draw.addRect(x - 8, y, x + 9, y + 10, color(rgb), 0, 0, 2);
                draw.addRect(x - 10, y - 5, x + 11, y + 1, color(rgb), 0, 0, 2);
                line(x, y - 6, x, y + 9, rgb, 2);
                for (int i : new int[]{-1, 1}) draw.addCircle(x + i * 3, y - 8, 3, color(rgb), 12, 1.7f);
            }
        }
    }

    private void navigation() {
        boolean inventory = style == Style.INVENTORY;
        fill(0, 0, W, 68, rail);
        fill(0, 68, 320, H - 68, rail);
        fill(319, 0, 1, H, railRule);
        fill(0, 67, W, 1, railRule);
        // Bound journal and bookmark.
        draw.addRect(28, 19, 53, 49, color(railInk), 2, 0, 2);
        fill(33, 19, 2, 30, railInk);
        fill(41, 18, 7, 13, railAccent);
        head(68, 34, railInk, "KnoxQuest");
        chevron(284, 34, -1, railMuted);
        chevron(354, 34, -1, railInk);
        chevron(401, 34, 1, railMuted);
        fill(435, 19, 1, 30, railRule);
        text(body, 464, 34, railMuted, tr("Camp"));
        chevron(560, 34, 1, railMuted);
        text(bold, 586, 34, railInk, tr("Workshop"));
        mark(1032, 34, State.READY, railAccent);
        text(bold, 1056, 34, railAccent, tr("Claim reward"));
        fill(1250, 19, 1, 30, railRule);
        draw.addCircle(1287, 32, 8, color(railInk), 24, 2);
        line(1293, 38, 1299, 44, railInk, 2);
        text(body, 1314, 34, railInk, tr("Search"));
        for (int i = 0; i < 3; i++) fill(1422 + 3 * i, 27 + 6 * i, 21 - i * 6, 2, railInk);
        text(body, 1458, 34, railInk, tr("All quests"));
        fill(1612, 19, 1, 30, railRule);
        text(body, 1640, 34, railInk, tr("Guide"));
        text(body, 1750, 34, railInk, tr("Settings"));
        close(1885, 34, railInk);

        String[] groups = {"First days", "Camp", "Past the fence"};
        String[] names = {"Getting started", "First aid", "Food and water", "Workshop", "Garden plot",
            "Campfire", "Road trips", "Fishing", "Radio"};
        String[] counts = {"5 / 5", "3 / 7", "4 / 6", "4 / 11", "1 / 5", "2 / 6", "1 / 8", "0 / 5", "0 / 7"};
        for (int i = 0; i < names.length; i++) {
            int y = 121 + i / 3 * 273;
            if (i % 3 == 0) {
                if (inventory) fill(0, y - 21, 319, 42, well);
                head(26, y, railInk, tr(groups[i / 3]));
                line(276, y - 3, 282, y + 3, railMuted, 2);
                line(282, y + 3, 288, y - 3, railMuted, 2);
            }
            y += 59 + i % 3 * 64;
            boolean active = i == 3;
            if (active) fill(0, y - 31, 319, 62, style == Style.MANUAL ? 0x49382b : raised);
            if (inventory) fill(0, y + 31, 319, 1, railRule);
            icon(CHAPTER_ICONS[i], 42, y, 32, false);
            text(active ? bold : body, 76, y, active ? railAccent : railInk, tr(names[i]));
            right(small, 293, y, active ? railAccent : railMuted, counts[i]);
        }
        fill(24, 950, 270, 1, railRule);
        text(bold, 26, 992, railInk, tr("Completed"));
        right(bold, 294, 992, railInk, "20 / 60");
        fill(26, 1026, 268, 6, railRule);
        fill(26, 1026, 89, 6, style == Style.MANUAL ? 0xb4cd9d : green);
    }

    private int tone(State state) {
        return switch (state) {
            case OPEN -> ink;
            case READY -> accent;
            case LOCKED -> muted;
            case DONE -> green;
        };
    }

    private void connect(int from, int to) {
        Node a = NODES.get(from), b = NODES.get(to);
        int x = a.x + 44, end = b.x - 71, mid = (a.x + b.x) / 2;
        int rgb = b.state == State.DONE ? green : b.state == State.READY ? accent : wire;
        int endY = b.y;
        if (style == Style.CLASSIC || style == Style.MANUAL) {
            draw.addBezierCubic(x, a.y, mid + 54, a.y, mid - 54, b.y, end, b.y, color(rgb), 2);
        } else {
            // Separate ports for the two cross-row prerequisites in the materials column.
            int offset = a.x == 1120 && a.y != b.y ? 24 : 0;
            endY -= offset;
            line(x, a.y + offset, mid, a.y + offset, rgb, 2);
            if (a.y != b.y) line(mid, a.y + offset, mid, endY, rgb, 2);
            line(mid, endY, end, endY, rgb, 2);
        }
        draw.addTriangleFilled(end - 1, endY - 5, end - 1, endY + 6, end + 10, endY, color(rgb));
    }

    private void node(Node n) {
        int x = n.x, y = n.y, rgb = tone(n.state);
        boolean locked = n.state == State.LOCKED, ready = n.state == State.READY;
        int edge = locked ? wire : rgb;
        if (style == Style.MANUAL) {
            draw.addCircleFilled(x, y, 54, color(n.state == State.OPEN ? 0xfffcf4 : panel), 64);
            draw.addCircle(x, y, 54, color(edge), 64, ready ? 3 : 1.5f);
            if (ready) draw.addCircle(x, y, 59, color(accent), 64, 1);
        } else if (style == Style.HARDWARE) {
            int cut = 12;
            for (int pass = 0; pass < 2; pass++) {
                draw.pathLineTo(x - 50 + cut, y - 50);
                draw.pathLineTo(x + 50, y - 50);
                draw.pathLineTo(x + 50, y + 50 - cut);
                draw.pathLineTo(x + 50 - cut, y + 50);
                draw.pathLineTo(x - 50, y + 50);
                draw.pathLineTo(x - 50, y - 50 + cut);
                if (pass == 0) draw.pathFillConvex(color(well));
                else draw.pathStroke(color(edge), 1, ready ? 3 : 2);
            }
        } else if (style == Style.CLASSIC && (x == 520 || x == 1720 || ready)) {
            for (int pass = 0; pass < 2; pass++) {
                for (int i = 0; i < 6; i++) {
                    float angle = (float) (i * Math.PI / 3);
                    draw.pathLineTo(x + 59 * (float) Math.sin(angle), y - 66 * (float) Math.cos(angle));
                }
                if (pass == 0) draw.pathFillConvex(color(well));
                else draw.pathStroke(color(edge), 1, ready ? 3 : 2);
            }
        } else if (style == Style.CLASSIC && y == 298) {
            draw.addCircleFilled(x, y, 53, color(well), 64);
            draw.addCircle(x, y, 53, color(edge), 64, 2);
        } else {
            frame(x - 50, y - 50, 100, 100, well, edge, ready ? 3 : style == Style.CLASSIC ? 2 : 1);
            fill(x - 48, y + 47, 96, 1, rule);
            fill(x + 47, y - 48, 1, 96, rule);
        }
        icon(n.icon, x, y, 64, locked);
        int start = x - (width(bold, tr(n.name)) + 28) / 2;
        mark(start + 9, y + 90, n.state, rgb);
        text(bold, start + 28, y + 90, rgb, tr(n.name));
    }

    private void graph() {
        draw.pushClipRect(320, 68, W, 1008);
        fill(320, 68, W - 320, 940, canvas);
        boolean tactical = style == Style.HARDWARE;
        if (tactical || style == Style.CLASSIC) {
            int spacing = tactical ? 25 : 50;
            int grid = tactical ? 0x202e3a : 0x232629;
            for (int x = 320; x < W; x += spacing) fill(x, 68, 1, 940, grid);
            for (int y = 73; y < 1008; y += spacing) fill(320, y, 1600, 1, grid);
            if (tactical) for (int x = 370; x < W; x += 150) for (int y = 198; y < 1008; y += 150) {
                fill(x - 4, y, 9, 1, rule);
                fill(x, y - 4, 1, 9, rule);
            }
        }
        String[] sections = {"Tools", "Materials", "Home defenses"};
        int[] left = {368, 968, 1268, 1868};
        for (int i = 0; i < 3; i++) {
            int x = left[i], span = left[i + 1] - x;
            text(bold, x, 130, muted, "0" + (i + 1));
            head(x + 46, 128, ink, tr(sections[i]));
            fill(x, 161, span - 24, 1, rule);
            if (style == Style.MANUAL && i > 0) fill(x - 12, 180, 1, 778, rule);
        }
        for (int i = 1; i <= 3; i++) {
            connect(0, i);
            connect(i, i + 3);
            connect(i + 3, i + 6);
            connect(i + 6, 10);
        }
        connect(4, 8);
        connect(5, 9);
        NODES.forEach(this::node);
        draw.popClipRect();
        fill(320, 1008, 1600, 72, panel);
        fill(320, 1008, 1600, 1, rule);
        String[] legend = {"Completed", "Available", "Reward ready", "Locked"};
        int x = 370;
        for (State state : State.values()) {
            mark(x, 1044, state, tone(state));
            String label = tr(legend[state.ordinal()]);
            text(bold, x + 24, 1044, tone(state), label);
            x += width(bold, label) + 78;
        }
        fill(1518, 1043, 17, 2, ink);
        text(bold, 1562, 1044, ink, "100 %");
        fill(1650, 1043, 17, 2, ink);
        fill(1657, 1036, 2, 17, ink);
        fill(1694, 1025, 1, 38, rule);
        text(body, 1720, 1044, ink, tr("Fit chapter"));
        for (int dx : new int[]{-1, 1}) for (int dy : new int[]{-1, 1}) {
            int u = 1860 + dx * 10, v = 1044 + dy * 10;
            line(u, v, u - dx * 7, v, ink, 2);
            line(u, v, u, v - dy * 7, ink, 2);
        }
    }

    private void slot(String key, int x, int y, int size, int count, boolean selected) {
        frame(x, y, size, size, well, selected ? accent : wire, selected ? 3 : 1);
        fill(x + 2, y + 2, size - 4, 1, style == Style.MANUAL ? rule : 0x050608);
        fill(x + 2, y + size - 3, size - 4, 1, style == Style.MANUAL ? panel : rule);
        int offset = count > 0 ? 6 : 0;
        icon(key, x + size / 2 - offset, y + size / 2 - offset, size - 18 - 2 * offset, false);
        if (count > 0) right(bold, x + size - 7, y + size - 15, selected ? accent : ink, Integer.toString(count));
    }

    private void wing(int x, String header, int... indices) {
        int y = 416;
        frame(x, y, 254, 53 + indices.length * 64, panel, rule, 1);
        fill(x + 1, y + 1, 252, 51, raised);
        text(bold, x + 20, y + 26, ink, header);
        chevron(x + 225, y + 26, x < W / 2 ? -1 : 1, muted);
        for (int i : indices) {
            Node node = NODES.get(i);
            fill(x + 1, y + 52, 252, 1, rule);
            icon(node.icon, x + 34, y + 84, 34, node.state == State.LOCKED);
            text(body, x + 66, y + 84, tone(node.state), tr(node.name));
            y += 64;
        }
    }

    private void modal() {
        draw.addRectFilled(0, 0, W, H, 0xb0080706);
        wing(218, tr("First"), 2);
        wing(1448, tr("Next"), 8, 9);
        frame(472, 222, 976, 636, panel, wire, 1);
        fill(473, 223, 974, 124, raised);
        slot("NailsBox", 504, 244, 82, 0, false);
        text(title, 612, 266, ink, tr(NODES.get(5).name));
        mark(624, 310, State.READY, accent);
        text(bold, 648, 310, accent, tr("Reward ready"));
        text(body, 1220, 284, ink, tr("Pin quest"));
        fill(1362, 265, 1, 38, rule);
        close(1405, 284, ink);
        fill(472, 347, 976, 1, rule);
        text(body, 504, 385, ink, tr("Check the shed out back. There's a jar of nails under the bench."));
        text(body, 504, 419, muted, tr("You keep all the items after the check."));
        fill(504, 456, 912, 1, rule);
        fill(970, 482, 1, 338, rule);
        head(504, 496, ink, tr("What to collect"));
        right(bold, 936, 496, green, tr("3 of 3"));
        String[] tasks = {"Nails", "Screws", "Wood glue"};
        String[] counts = {"20 / 20", "10 / 10", "1 / 1"};
        for (int i = 0; i < 3; i++) {
            int y = 568 + 96 * i;
            slot(TASKS[i], 504, y - 32, 64, 0, false);
            text(bold, 588, y - (i == 2 ? 13 : 0), ink, tr(tasks[i]));
            if (i == 2) text(small, 588, y + 14, muted, tr("Optional"));
            right(bold, 898, y, green, counts[i]);
            mark(926, y, State.DONE, green);
            if (i != 2) fill(504, y + 48, 432, 1, rule);
        }
        head(1004, 496, ink, tr("Reward"));
        text(body, 1004, 548, ink, tr("Carpentry"));
        right(bold, 1416, 548, ink, tr("+50 XP"));
        text(body, 1004, 582, muted, tr("For the glue"));
        right(bold, 1416, 582, ink, tr("+25 XP"));
        text(bold, 1004, 634, ink, tr("Choose one"));
        for (int i = 0; i < 3; i++) slot(CHOICES[i], 1004 + i * 92, 660, 80, new int[]{2, 3, 1}[i], i == 1);
        mark(1296, 684, State.DONE, accent);
        text(bold, 1316, 684, accent, tr("Selected"));
        text(small, 1288, 716, ink, tr("Duct tape"));
        frame(1004, 770, 412, 56, accent, accent, 1);
        String claim = tr("Claim reward");
        text(bold, 1210 - width(bold, claim) / 2, 798, style == Style.MANUAL ? panel : well, claim);
    }

    private void capture(ImGuiImplGl3 gl, boolean showModal, BufferedImage sheet) throws IOException {
        glClear(GL_COLOR_BUFFER_BIT);
        ImGui.newFrame();
        draw = ImGui.getBackgroundDrawList();
        navigation();
        graph();
        if (showModal) modal();
        ImGui.render();
        var commands = ImGui.getDrawData();
        gl.renderDrawData(commands);
        ImGui.freeDrawData(commands);
        var pixels = ByteBuffer.allocateDirect(W * H * 4);
        glReadPixels(0, 0, W, H, GL_RGBA, GL_UNSIGNED_BYTE, pixels);
        int error = glGetError();
        if (error != GL_NO_ERROR) throw new IllegalStateException("GL error: " + error);
        var frame = new BufferedImage(W, H, BufferedImage.TYPE_INT_RGB);
        for (int y = H - 1; y >= 0; y--) for (int x = 0; x < W; x++) frame.setRGB(x, y, pixels.getInt() >>> 8);
        int i = style.ordinal();
        sheet.getRaster().setRect(W * (i % 2), H * (i / 2), frame.getRaster());
        Path dir = Files.createDirectories(OUT.resolve("abcd".substring(i, i + 1)));
        Path file = dir.resolve(showModal ? "modal.png" : "overview.png");
        ImageIO.write(frame, "png", file.toFile());
        System.out.println(style + " " + file + " GL_NO_ERROR");
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 1) try (var reader = Files.newBufferedReader(Path.of(args[1]))) { labels.load(reader); }
        ImageIO.setUseCache(false);
        Path packs = Path.of(args[0], "media", "texturepacks");
        if (!glfwInit()) throw new IllegalStateException("GLFW");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        long window = glfwCreateWindow(W, H, "Offline design lab", 0, 0);
        if (window == 0) throw new IllegalStateException("GLFW window");
        try {
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println(glGetString(GL_RENDERER) + " / " + glGetString(GL_VERSION));
            var wanted = new java.util.HashSet<>(List.of(CHAPTER_ICONS));
            NODES.forEach(n -> wanted.add(n.icon));
            wanted.addAll(List.of(TASKS));
            wanted.addAll(List.of(CHOICES));
            loadIcons(packs.resolve("UI.pack"), wanted);
            loadIcons(packs.resolve("UI2.pack"), wanted);
            wanted.removeAll(ICONS.keySet());
            if (!wanted.isEmpty()) throw new IOException("Missing vanilla icons: " + wanted);
            System.out.println(ICONS.size() + " vanilla textures");
            glBindFramebuffer(GL_FRAMEBUFFER, glGenFramebuffers());
            glBindRenderbuffer(GL_RENDERBUFFER, glGenRenderbuffers());
            glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, W, H);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, glGetInteger(GL_RENDERBUFFER_BINDING));
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE) throw new IllegalStateException("FBO");
            glViewport(0, 0, W, H);
            var overview = new BufferedImage(W * 2, H * 2, BufferedImage.TYPE_INT_RGB);
            var modal = new BufferedImage(W * 2, H * 2, BufferedImage.TYPE_INT_RGB);
            for (Style style : Style.values()) {
                ImGui.createContext();
                var io = ImGui.getIO();
                io.setIniFilename(null);
                io.setDisplaySize(W, H);
                io.setDeltaTime(1f / 60);
                var renderer = new DesignLabRenderer(style);
                var gl = new ImGuiImplGl3();
                gl.init("#version 130");
                try {
                    renderer.capture(gl, false, overview);
                    renderer.capture(gl, true, modal);
                } finally {
                    gl.dispose();
                    ImGui.destroyContext();
                }
            }
            ImageIO.write(overview, "png", OUT.resolve("compare_overview.png").toFile());
            ImageIO.write(modal, "png", OUT.resolve("compare_modal.png").toFile());
        } finally {
            glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
