package io.github.xhthc.knoxquest.ui.fx;

/**
 * Unified pixel-snapped vector glyph library for KnoxQuest right-rail, sidebar, editor, and status icons.
 *
 * <p>All 25 glyphs are authored on a canonical {@code 24x24} optical grid with a {@code 1.5px}
 * nominal stroke at {@code 20px} size, scaling cleanly across {@code uiScale 85%..125%} and icon
 * sizes {@code 16px..32px}. Horizontal and vertical strokes snap to physical pixel centers
 * ({@code Math.floor(v) + 0.5f}) for razor-sharp rendering at 1366x768, 1920x1080, and 2560x1440.
 * Zero emoji, zero font fallbacks, and zero per-frame heap allocations.
 */
public final class IconGlyphs {
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final float BASE_VIEWBOX = 24.0f;

    public enum Glyph {
        GIFT("gift"),
        PIN("pin"),
        PIN_FILLED("pinFilled"),
        SEARCH("search"),
        TEAMS("teams"),
        FILTER("filter"),
        INFO("info"),
        EMERGENCY("emergency"),
        SETTINGS("settings"),
        PENCIL("pencil"),
        CLOSE("close"),
        CHEVRON_LEFT("chevronLeft"),
        CHEVRON_RIGHT("chevronRight"),
        LOCK("lock"),
        CHECK("check"),
        LINK("link"),
        UNDO("undo"),
        REDO("redo"),
        SAVE("save"),
        FOLDER("folder"),
        EXPORT_ICON("exportIcon"),
        IMPORT_ICON("importIcon"),
        MAP_PIN("mapPin"),
        RECIPE_BOOK("recipeBook"),
        COMPASS("compass");

        private final String key;

        Glyph(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    private static final Glyph[] GLYPHS = Glyph.values();

    private IconGlyphs() {
    }

    /** Resolves a glyph by its canonical camelCase key (returns {@code null} if unknown). */
    public static Glyph fromKey(String key) {
        if (key == null) {
            return null;
        }
        for (Glyph g : GLYPHS) {
            if (g.key.equals(key)) {
                return g;
            }
        }
        return null;
    }

    /** Maps existing {@code FieldAtlas} tool names to their unified {@link Glyph}. */
    public static Glyph fromToolName(String toolName) {
        if (toolName == null) {
            return null;
        }
        return switch (toolName) {
            case "ClaimAll" -> Glyph.GIFT;
            case "Sidebar", "SmartPin" -> Glyph.PIN;
            case "Search" -> Glyph.SEARCH;
            case "Teams" -> Glyph.TEAMS;
            case "Filter" -> Glyph.FILTER;
            case "Guide" -> Glyph.INFO;
            case "Emergency" -> Glyph.EMERGENCY;
            case "Settings" -> Glyph.SETTINGS;
            case "Edit" -> Glyph.PENCIL;
            case "Close" -> Glyph.CLOSE;
            case "Back" -> Glyph.CHEVRON_LEFT;
            case "Forward" -> Glyph.CHEVRON_RIGHT;
            default -> fromKey(toolName);
        };
    }

    /** Optical stroke thickness for the given logical icon size (nominal {@code 1.5px} at {@code 20px}). */
    public static float strokeWeight(float size) {
        float w = 1.5f * (size / 20.0f);
        return Math.max(1.25f, Math.min(2.6f, w));
    }

    /** Snaps a stroke coordinate to a physical pixel center ({@code floor(v) + 0.5f}). */
    public static float snap(float v) {
        return (float) Math.floor(v) + 0.5f;
    }

    private static float snapEdge(float v) {
        return Math.round(v);
    }

    /**
     * Draws {@code glyph} centered at {@code (cx, cy)} within a {@code size x size} bounding box.
     */
    public static void draw(FxDraw d, Glyph glyph, float cx, float cy, float size, int color) {
        if (d == null || glyph == null || !Float.isFinite(cx) || !Float.isFinite(cy) || !Float.isFinite(size) || size <= 2.0f) {
            return;
        }
        float u = size / BASE_VIEWBOX;
        float t = strokeWeight(size);
        switch (glyph) {
            case GIFT -> drawGift(d, cx, cy, u, t, color);
            case PIN -> drawPin(d, cx, cy, u, t, color, false);
            case PIN_FILLED -> drawPin(d, cx, cy, u, t, color, true);
            case SEARCH -> drawSearch(d, cx, cy, u, t, color);
            case TEAMS -> drawTeams(d, cx, cy, u, t, color);
            case FILTER -> drawFilter(d, cx, cy, u, t, color);
            case INFO -> drawInfo(d, cx, cy, u, t, color);
            case EMERGENCY -> drawEmergency(d, cx, cy, u, t, color);
            case SETTINGS -> drawSettings(d, cx, cy, u, t, color);
            case PENCIL -> drawPencil(d, cx, cy, u, t, color);
            case CLOSE -> drawClose(d, cx, cy, u, t, color);
            case CHEVRON_LEFT -> drawChevron(d, cx, cy, u, t, color, -1.0f);
            case CHEVRON_RIGHT -> drawChevron(d, cx, cy, u, t, color, 1.0f);
            case LOCK -> drawLock(d, cx, cy, u, t, color);
            case CHECK -> drawCheck(d, cx, cy, u, t, color);
            case LINK -> drawLink(d, cx, cy, u, t, color);
            case UNDO -> drawHistoryArrow(d, cx, cy, u, t, color, -1.0f);
            case REDO -> drawHistoryArrow(d, cx, cy, u, t, color, 1.0f);
            case SAVE -> drawSave(d, cx, cy, u, t, color);
            case FOLDER -> drawFolder(d, cx, cy, u, t, color);
            case EXPORT_ICON -> drawTransfer(d, cx, cy, u, t, color, true);
            case IMPORT_ICON -> drawTransfer(d, cx, cy, u, t, color, false);
            case MAP_PIN -> drawMapPin(d, cx, cy, u, t, color);
            case RECIPE_BOOK -> drawRecipeBook(d, cx, cy, u, t, color);
            case COMPASS -> drawCompass(d, cx, cy, u, t, color);
        }
    }

    private static void drawGift(FxDraw d, float cx, float cy, float u, float t, int c) {
        float xMid = snap(cx);
        float lidTop = snap(cy - 4.0f * u);
        float lidBot = snap(cy - 0.5f * u);
        float bodyBot = snap(cy + 8.5f * u);
        // Lid and lower gift box.
        d.rect(snap(cx - 8.5f * u), lidTop, snap(cx + 8.5f * u), lidBot, c, 0.0f, t);
        d.rect(snap(cx - 7.0f * u), lidBot, snap(cx + 7.0f * u), bodyBot, c, 0.0f, t);
        // Vertical ribbon.
        d.line(xMid, lidTop, xMid, bodyBot, c, t);
        // Symmetrical geometric bow loops.
        float bowR = Math.max(2.0f, 2.5f * u);
        float bowY = lidTop - bowR * 0.85f;
        d.circle(xMid - bowR * 1.05f, bowY, bowR, c, 14, t * 0.9f);
        d.circle(xMid + bowR * 1.05f, bowY, bowR, c, 14, t * 0.9f);
    }

    private static void drawPin(FxDraw d, float cx, float cy, float u, float t, int c, boolean filled) {
        // 45-degree tactical pushpin: top-right cap, angled shaft, crossbar flange, lower-left needle.
        float capX1 = cx + 0.5f * u, capY1 = cy - 8.5f * u;
        float capX2 = cx + 8.5f * u, capY2 = cy - 0.5f * u;
        float midX1 = cx - 3.5f * u, midY1 = cy - 1.5f * u;
        float midX2 = cx + 1.5f * u, midY2 = cy + 3.5f * u;
        float flX1 = cx - 6.0f * u, flY1 = cy - 2.5f * u;
        float flX2 = cx + 2.5f * u, flY2 = cy + 6.0f * u;
        float tipX = cx - 8.5f * u, tipY = cy + 8.5f * u;

        if (filled) {
            // Solid tapered pushpin barrel + crisp cap bar and crossbar flange (matches outline silhouette 1:1).
            d.pathLineTo(cx + 1.8f * u, cy - 7.2f * u);
            d.pathLineTo(cx + 7.2f * u, cy - 1.8f * u);
            d.pathLineTo(midX2, midY2);
            d.pathLineTo(midX1, midY1);
            d.pathFillConvex(c);
            d.line(capX1, capY1, capX2, capY2, c, t * 1.25f);
            d.line(flX1, flY1, flX2, flY2, c, t * 1.25f);
            d.line(cx - 1.8f * u, cy + 1.8f * u, tipX, tipY, c, t * 1.15f);
        } else {
            // Crisp architectural outline.
            d.line(capX1, capY1, capX2, capY2, c, t);
            d.line(cx + 1.8f * u, cy - 7.2f * u, midX1, midY1, c, t);
            d.line(cx + 7.2f * u, cy - 1.8f * u, midX2, midY2, c, t);
            d.line(flX1, flY1, flX2, flY2, c, t * 1.05f);
            d.line(cx - 1.8f * u, cy + 1.8f * u, tipX, tipY, c, t);
        }
    }

    private static void drawSearch(FxDraw d, float cx, float cy, float u, float t, int c) {
        float gx = cx - 1.8f * u;
        float gy = cy - 1.8f * u;
        float r = 6.0f * u;
        d.circle(gx, gy, r, c, 24, t);
        float join = r * 0.7071f;
        d.line(gx + join, gy + join, cx + 8.2f * u, cy + 8.2f * u, c, t * 1.15f);
    }

    private static void drawTeams(FxDraw d, float cx, float cy, float u, float t, int c) {
        // Primary member (left-center)
        float lx = snap(cx - 2.6f * u);
        float ly = cy - 3.6f * u;
        d.circle(lx, ly, 2.9f * u, c, 18, t);
        float shTop = snap(cy + 2.0f * u);
        float shBot = snap(cy + 8.0f * u);
        d.pathLineTo(snap(lx - 5.4f * u), shBot);
        d.pathLineTo(snap(lx - 4.8f * u), snap(cy + 3.2f * u));
        d.pathLineTo(snap(lx - 2.4f * u), shTop);
        d.pathLineTo(snap(lx + 2.4f * u), shTop);
        d.pathLineTo(snap(lx + 4.8f * u), snap(cy + 3.2f * u));
        d.pathLineTo(snap(lx + 5.4f * u), shBot);
        d.pathStroke(c, false, t);

        // Secondary teammate (right-back)
        float rx = snap(cx + 5.0f * u);
        float ry = cy - 2.8f * u;
        d.circle(rx, ry, 2.3f * u, c, 16, t * 0.92f);
        d.pathLineTo(snap(rx - 0.6f * u), snap(cy + 2.2f * u));
        d.pathLineTo(snap(rx + 2.4f * u), snap(cy + 2.2f * u));
        d.pathLineTo(snap(rx + 4.2f * u), snap(cy + 4.0f * u));
        d.pathLineTo(snap(rx + 4.4f * u), shBot);
        d.pathStroke(c, false, t * 0.92f);
    }

    private static void drawFilter(FxDraw d, float cx, float cy, float u, float t, int c) {
        float topY = snap(cy - 7.5f * u);
        float neckY = snap(cy + 0.5f * u);
        float leftTop = snap(cx - 8.5f * u);
        float rightTop = snap(cx + 8.5f * u);
        float leftNeck = snap(cx - 2.0f * u);
        float rightNeck = snap(cx + 2.0f * u);
        float botLeft = snap(cy + 8.5f * u);
        float botRight = snap(cy + 6.0f * u);

        d.pathLineTo(leftTop, topY);
        d.pathLineTo(rightTop, topY);
        d.pathLineTo(rightNeck, neckY);
        d.pathLineTo(rightNeck, botRight);
        d.pathLineTo(leftNeck, botLeft);
        d.pathLineTo(leftNeck, neckY);
        d.pathStroke(c, true, t);
    }

    private static void drawInfo(FxDraw d, float cx, float cy, float u, float t, int c) {
        // Pure-vector outer circle + crisp stem + top dot (zero font dependency).
        d.circle(cx, cy, 8.8f * u, c, 28, t);
        float x = snap(cx);
        d.line(x, snap(cy - 0.8f * u), x, snap(cy + 5.0f * u), c, t * 1.15f);
        float dotHalf = Math.max(0.85f, t * 0.62f);
        float dotY = snapEdge(cy - 4.0f * u);
        d.rectFilled(snapEdge(cx) - dotHalf, dotY - dotHalf, snapEdge(cx) + dotHalf, dotY + dotHalf, c, 0.0f);
    }

    private static void drawEmergency(FxDraw d, float cx, float cy, float u, float t, int c) {
        float boxTop = snap(cy - 5.0f * u);
        float boxBot = snap(cy + 8.0f * u);
        float left = snap(cx - 9.0f * u);
        float right = snap(cx + 9.0f * u);
        // Medkit body + top handle.
        d.rect(left, boxTop, right, boxBot, c, 0.0f, t);
        d.pathLineTo(snap(cx - 3.6f * u), boxTop);
        d.pathLineTo(snap(cx - 3.6f * u), snap(cy - 8.2f * u));
        d.pathLineTo(snap(cx + 3.6f * u), snap(cy - 8.2f * u));
        d.pathLineTo(snap(cx + 3.6f * u), boxTop);
        d.pathStroke(c, false, t);
        // Centered tactical medical cross.
        float midX = snap(cx);
        float midY = snap(cy + 1.5f * u);
        float arm = 3.6f * u;
        d.line(midX - arm, midY, midX + arm, midY, c, t * 1.15f);
        d.line(midX, midY - arm, midX, midY + arm, c, t * 1.15f);
    }

    private static void drawSettings(FxDraw d, float cx, float cy, float u, float t, int c) {
        float outerR = 6.2f * u;
        float innerR = 2.6f * u;
        float toothOuter = 9.0f * u;
        d.circle(cx, cy, outerR, c, 24, t);
        d.circle(cx, cy, innerR, c, 16, t * 0.92f);
        for (int i = 0; i < 8; i++) {
            double a = i * (TAU / 8.0);
            float ca = (float) Math.cos(a);
            float sa = (float) Math.sin(a);
            d.line(cx + ca * outerR, cy + sa * outerR, cx + ca * toothOuter, cy + sa * toothOuter, c, t * 1.2f);
        }
    }

    private static void drawPencil(FxDraw d, float cx, float cy, float u, float t, int c) {
        float tipX = cx - 8.2f * u, tipY = cy + 8.2f * u;
        float nibAX = cx - 7.0f * u, nibAY = cy + 2.8f * u;
        float nibBX = cx - 2.8f * u, nibBY = cy + 7.0f * u;
        float topAX = cx + 4.0f * u, topAY = cy - 8.2f * u;
        float topBX = cx + 8.2f * u, topBY = cy - 4.0f * u;

        d.pathLineTo(nibAX, nibAY);
        d.pathLineTo(topAX, topAY);
        d.pathLineTo(topBX, topBY);
        d.pathLineTo(nibBX, nibBY);
        d.pathLineTo(tipX, tipY);
        d.pathStroke(c, true, t);
        // Eraser collar line + nib fill.
        d.line(cx + 1.8f * u, cy - 6.0f * u, cx + 6.0f * u, cy - 1.8f * u, c, t * 0.9f);
        d.triangleFilled(tipX, tipY, nibAX, nibAY, nibBX, nibBY, c);
    }

    private static void drawClose(FxDraw d, float cx, float cy, float u, float t, int c) {
        float r = 6.6f * u;
        d.line(cx - r, cy - r, cx + r, cy + r, c, t * 1.08f);
        d.line(cx - r, cy + r, cx + r, cy - r, c, t * 1.08f);
    }

    private static void drawChevron(FxDraw d, float cx, float cy, float u, float t, int c, float dir) {
        float tipX = cx + dir * 3.2f * u;
        float backX = cx - dir * 3.2f * u;
        float armY = 6.4f * u;
        d.pathLineTo(backX, cy - armY);
        d.pathLineTo(tipX, cy);
        d.pathLineTo(backX, cy + armY);
        d.pathStroke(c, false, t * 1.08f);
    }

    private static void drawLock(FxDraw d, float cx, float cy, float u, float t, int c) {
        float bodyTop = snap(cy - 1.0f * u);
        float bodyBot = snap(cy + 8.5f * u);
        float left = snap(cx - 7.0f * u);
        float right = snap(cx + 7.0f * u);
        // Shackle arch (clean U-shape polyline).
        float shR = 4.2f * u;
        float archY = cy - 4.2f * u;
        d.pathLineTo(snap(cx - shR), bodyTop);
        for (int i = 0; i <= 10; i++) {
            double a = Math.PI + (Math.PI * i / 10.0);
            d.pathLineTo(cx + (float) Math.cos(a) * shR, archY + (float) Math.sin(a) * shR);
        }
        d.pathLineTo(snap(cx + shR), bodyTop);
        d.pathStroke(c, false, t);
        // Padlock body + crisp keyhole stem.
        d.rect(left, bodyTop, right, bodyBot, c, 0.0f, t);
        float midX = snap(cx);
        d.line(midX, snap(cy + 2.2f * u), midX, snap(cy + 5.6f * u), c, t * 1.15f);
    }

    private static void drawCheck(FxDraw d, float cx, float cy, float u, float t, int c) {
        d.pathLineTo(cx - 7.4f * u, cy + 0.4f * u);
        d.pathLineTo(cx - 2.2f * u, cy + 5.8f * u);
        d.pathLineTo(cx + 7.8f * u, cy - 5.6f * u);
        d.pathStroke(c, false, t * 1.15f);
    }

    private static void drawLink(FxDraw d, float cx, float cy, float u, float t, int c) {
        // Two interlocked diagonal chain segments + central bridge.
        float s = 0.70710678f;
        // Upper-right link U
        drawRotatedU(d, cx + 2.8f * u, cy - 2.8f * u, 3.2f * u, 4.6f * u, s, -s, c, t);
        // Lower-left link U
        drawRotatedU(d, cx - 2.8f * u, cy + 2.8f * u, 3.2f * u, 4.6f * u, -s, s, c, t);
        // Central connecting bar.
        d.line(cx - 2.8f * u, cy + 2.8f * u, cx + 2.8f * u, cy - 2.8f * u, c, t);
    }

    private static void drawRotatedU(
            FxDraw d, float ox, float oy, float halfW, float len, float ux, float uy, int c, float t) {
        // ux, uy is unit direction pointing toward the closed end of the U.
        float px = -uy;
        float py = ux;
        float baseX = ox - ux * (len * 0.35f);
        float baseY = oy - uy * (len * 0.35f);
        float tipX = ox + ux * (len * 0.65f);
        float tipY = oy + uy * (len * 0.65f);
        d.pathLineTo(baseX - px * halfW, baseY - py * halfW);
        d.pathLineTo(tipX - px * halfW, tipY - py * halfW);
        d.pathLineTo(tipX + px * halfW, tipY + py * halfW);
        d.pathLineTo(baseX + px * halfW, baseY + py * halfW);
        d.pathStroke(c, false, t);
    }

    private static void drawHistoryArrow(FxDraw d, float cx, float cy, float u, float t, int c, float dir) {
        // dir = -1 for UNDO (points left), dir = +1 for REDO (points right).
        float topY = snap(cy - 3.6f * u);
        float botY = snap(cy + 6.4f * u);
        float headX = cx + dir * 7.6f * u;
        float curveX = cx - dir * 3.0f * u;
        float midY = (topY + botY) * 0.5f;
        float r = (botY - topY) * 0.5f;

        // Open arrowhead.
        d.pathLineTo(headX - dir * 3.8f * u, topY - 3.8f * u);
        d.pathLineTo(headX, topY);
        d.pathLineTo(headX - dir * 3.8f * u, topY + 3.8f * u);
        d.pathStroke(c, false, t);

        // Shaft + semicircular return arc.
        d.pathLineTo(headX, topY);
        d.pathLineTo(curveX, topY);
        for (int i = 1; i <= 8; i++) {
            double a = -Math.PI * 0.5 - dir * (Math.PI * i / 8.0);
            d.pathLineTo(curveX + (float) Math.cos(a) * r, midY + (float) Math.sin(a) * r);
        }
        d.pathLineTo(cx + dir * 3.2f * u, botY);
        d.pathStroke(c, false, t);
    }

    private static void drawSave(FxDraw d, float cx, float cy, float u, float t, int c) {
        float x1 = snap(cx - 8.0f * u);
        float y1 = snap(cy - 8.0f * u);
        float x2 = snap(cx + 8.0f * u);
        float y2 = snap(cy + 8.0f * u);
        float cut = 3.6f * u;
        // Chamfered outer diskette contour.
        d.pathLineTo(x1, y1);
        d.pathLineTo(x2 - cut, y1);
        d.pathLineTo(x2, y1 + cut);
        d.pathLineTo(x2, y2);
        d.pathLineTo(x1, y2);
        d.pathStroke(c, true, t);
        // Top metal shutter + bottom label area.
        d.rect(snap(cx - 4.4f * u), y1, snap(cx + 2.8f * u), snap(cy - 2.6f * u), c, 0.0f, t * 0.9f);
        d.rect(snap(cx - 4.8f * u), snap(cy + 1.6f * u), snap(cx + 4.8f * u), y2, c, 0.0f, t * 0.9f);
    }

    private static void drawFolder(FxDraw d, float cx, float cy, float u, float t, int c) {
        float x1 = snap(cx - 8.8f * u);
        float x2 = snap(cx + 8.8f * u);
        float yTop = snap(cy - 7.0f * u);
        float yStep = snap(cy - 4.2f * u);
        float yBot = snap(cy + 7.4f * u);
        d.pathLineTo(x1, yTop);
        d.pathLineTo(snap(cx - 2.2f * u), yTop);
        d.pathLineTo(snap(cx - 0.2f * u), yStep);
        d.pathLineTo(x2, yStep);
        d.pathLineTo(x2, yBot);
        d.pathLineTo(x1, yBot);
        d.pathStroke(c, true, t);
    }

    private static void drawTransfer(FxDraw d, float cx, float cy, float u, float t, int c, boolean exportUp) {
        // Bottom open U-tray.
        float x1 = snap(cx - 8.0f * u);
        float x2 = snap(cx + 8.0f * u);
        float trayTop = snap(cy + 2.2f * u);
        float trayBot = snap(cy + 8.2f * u);
        d.pathLineTo(x1, trayTop);
        d.pathLineTo(x1, trayBot);
        d.pathLineTo(x2, trayBot);
        d.pathLineTo(x2, trayTop);
        d.pathStroke(c, false, t);

        // Vertical arrow shaft + directional head.
        float xMid = snap(cx);
        float yTop = snap(cy - 8.2f * u);
        float yBot = snap(cy + 3.2f * u);
        d.line(xMid, yTop, xMid, yBot, c, t);
        float wing = 3.8f * u;
        if (exportUp) {
            d.pathLineTo(xMid - wing, yTop + wing);
            d.pathLineTo(xMid, yTop);
            d.pathLineTo(xMid + wing, yTop + wing);
        } else {
            d.pathLineTo(xMid - wing, yBot - wing);
            d.pathLineTo(xMid, yBot);
            d.pathLineTo(xMid + wing, yBot - wing);
        }
        d.pathStroke(c, false, t);
    }

    private static void drawMapPin(FxDraw d, float cx, float cy, float u, float t, int c) {
        float headY = cy - 2.6f * u;
        float r = 6.2f * u;
        // Upper circular dome from lower-right through top to lower-left, converging at bottom tip.
        for (int i = 0; i <= 14; i++) {
            double a = (-Math.PI * 0.18) + (Math.PI * 1.36) * (i / 14.0);
            d.pathLineTo(cx + (float) Math.cos(a) * r, headY - (float) Math.sin(a) * r);
        }
        d.pathLineTo(cx, cy + 9.0f * u);
        d.pathStroke(c, true, t);
        d.circle(cx, headY, 2.3f * u, c, 16, t * 0.92f);
    }

    private static void drawRecipeBook(FxDraw d, float cx, float cy, float u, float t, int c) {
        float x1 = snap(cx - 7.4f * u);
        float x2 = snap(cx + 7.4f * u);
        float y1 = snap(cy - 8.6f * u);
        float y2 = snap(cy + 8.6f * u);
        float spine = snap(cx - 4.0f * u);
        // Book cover + bound spine line.
        d.rect(x1, y1, x2, y2, c, 0.0f, t);
        d.line(spine, y1, spine, y2, c, t * 0.95f);
        // Top-right bookmark tab + two ruled text lines.
        float markL = snap(cx + 2.2f * u);
        float markR = snap(cx + 5.2f * u);
        d.rectFilled(markL, y1, markR, snap(cy - 3.6f * u), c, 0.0f);
        d.line(snap(cx - 1.4f * u), snap(cy + 0.6f * u), snap(cx + 4.8f * u), snap(cy + 0.6f * u), c, t * 0.85f);
        d.line(snap(cx - 1.4f * u), snap(cy + 4.0f * u), snap(cx + 3.2f * u), snap(cy + 4.0f * u), c, t * 0.85f);
    }

    private static void drawCompass(FxDraw d, float cx, float cy, float u, float t, int c) {
        float r = 8.8f * u;
        d.circle(cx, cy, r, c, 28, t);
        // Crisp 4 cardinal calibration ticks on the inner bezel.
        float tickIn = r - 1.8f * u;
        float xMid = snap(cx);
        float yMid = snap(cy);
        d.line(xMid, cy - r, xMid, cy - tickIn, c, t * 0.85f);
        d.line(xMid, cy + r, xMid, cy + tickIn, c, t * 0.85f);
        d.line(cx - r, yMid, cx - tickIn, yMid, c, t * 0.85f);
        d.line(cx + r, yMid, cx + tickIn, yMid, c, t * 0.85f);
        // NE-SW tactical compass diamond needle (filled north half + outlined south half).
        float tip = 5.4f * u;
        float waist = 2.0f * u;
        d.triangleFilled(cx + tip * 0.72f, cy - tip * 0.72f, cx - waist * 0.72f, cy - waist * 0.72f, cx + waist * 0.72f, cy + waist * 0.72f, c);
        d.pathLineTo(cx - waist * 0.72f, cy - waist * 0.72f);
        d.pathLineTo(cx - tip * 0.72f, cy + tip * 0.72f);
        d.pathLineTo(cx + waist * 0.72f, cy + waist * 0.72f);
        d.pathStroke(c, false, t * 0.9f);
    }
}
