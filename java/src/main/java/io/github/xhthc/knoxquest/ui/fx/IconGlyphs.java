package io.github.xhthc.knoxquest.ui.fx;

/**
 * Unified pixel-snapped vector glyph library for KnoxQuest right-rail, sidebar, editor, and status icons.
 *
 * <p>All 25 glyphs are authored on a canonical {@code 24x24} optical grid with a {@code 1.5px}
 * nominal stroke at {@code 20px} size, scaling cleanly across {@code uiScale 85%..125%} and icon
 * sizes {@code 16px..32px}. Snap paired edges by their distance from a common center.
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

    private static float span(float v,float pixel) {
        return Math.round(v/pixel)*pixel;
    }

    /**
     * Draws {@code glyph} centered at {@code (cx, cy)} within a {@code size x size} bounding box.
     */
    public static void draw(FxDraw d, Glyph glyph, float cx, float cy, float size, int color) {
        draw(d,glyph,cx,cy,size,color,1);
    }

    public static void draw(FxDraw d, Glyph glyph, float cx, float cy, float size, int color, float pixel) {
        if (d == null || glyph == null || !Float.isFinite(cx) || !Float.isFinite(cy) || !Float.isFinite(size) || size <= 2.0f
                || !Float.isFinite(pixel) || pixel<=0) {
            return;
        }
        float u = size / BASE_VIEWBOX;
        float t = strokeWeight(size/pixel)*pixel;
        switch (glyph) {
            case GIFT -> drawGift(d, cx, cy, u, t, color, pixel);
            case PIN -> drawPin(d, cx, cy, u, t, color, false);
            case PIN_FILLED -> drawPin(d, cx, cy, u, t, color, true);
            case SEARCH -> drawSearch(d, cx, cy, u, t, color);
            case TEAMS -> drawTeams(d, cx, cy, u, t, color);
            case FILTER -> drawFilter(d, cx, cy, u, t, color, pixel);
            case INFO -> drawInfo(d, cx, cy, u, t, color);
            case EMERGENCY -> drawEmergency(d, cx, cy, u, t, color, pixel);
            case SETTINGS -> drawSettings(d, cx, cy, u, t, color);
            case PENCIL -> drawPencil(d, cx, cy, u, t, color);
            case CLOSE -> drawClose(d, cx, cy, u, t, color);
            case CHEVRON_LEFT -> drawChevron(d, cx, cy, u, t, color, -1.0f);
            case CHEVRON_RIGHT -> drawChevron(d, cx, cy, u, t, color, 1.0f);
            case LOCK -> drawLock(d, cx, cy, u, t, color, pixel);
            case CHECK -> drawCheck(d, cx, cy, u, t, color);
            case LINK -> drawLink(d, cx, cy, u, t, color);
            case UNDO -> drawHistoryArrow(d, cx, cy, u, t, color, -1.0f);
            case REDO -> drawHistoryArrow(d, cx, cy, u, t, color, 1.0f);
            case SAVE -> drawSave(d, cx, cy, u, t, color, pixel);
            case FOLDER -> drawFolder(d, cx, cy, u, t, color, pixel);
            case EXPORT_ICON -> drawTransfer(d, cx, cy, u, t, color, true, pixel);
            case IMPORT_ICON -> drawTransfer(d, cx, cy, u, t, color, false, pixel);
            case MAP_PIN -> drawMapPin(d, cx, cy, u, t, color);
            case RECIPE_BOOK -> drawRecipeBook(d, cx, cy, u, t, color, pixel);
            case COMPASS -> drawCompass(d, cx, cy, u, t, color);
        }
    }

    private static void drawGift(FxDraw d, float cx, float cy, float u, float t, int c, float pixel) {
        float lid=span(8.5f*u,pixel), body=span(7*u,pixel), top=cy-span(4*u,pixel);
        float bow=2.65f*u;
        d.circle(cx-bow,cy-lid+bow,bow,c,16,t*.9f);
        d.circle(cx+bow,cy-lid+bow,bow,c,16,t*.9f);
        d.rect(cx-lid,top,cx+lid,cy+.5f,c,0,t);
        d.pathLineTo(cx-body,cy);
        d.pathLineTo(cx-body,cy+lid);
        d.pathLineTo(cx+body,cy+lid);
        d.pathLineTo(cx+body,cy);
        d.pathStroke(c,false,t);
        d.line(cx,top,cx,cy+lid,c,t);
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
        float gx = cx - 2.0f * u;
        float gy = cy - 2.0f * u;
        float r = 6.0f * u;
        d.circle(gx, gy, r, c, 24, t);
        float join = r * 0.7071f;
        d.line(gx + join-.5f, gy + join-.5f, cx + 8*u, cy + 8*u, c, t * 1.15f);
    }

    private static void drawTeams(FxDraw d, float cx, float cy, float u, float t, int c) {
        // Primary member (left-center)
        float lx=cx-3.4f*u, shTop=cy+1.5f*u, shBot=cy+7.5f*u;
        d.circle(lx,cy-4.3f*u,3.2f*u,c,20,t);
        d.pathLineTo(lx-5.4f*u,shBot);
        d.pathLineTo(lx-5.4f*u,cy+3.2f*u);
        d.pathLineTo(lx-2.4f*u,shTop);
        d.pathLineTo(lx+2.4f*u,shTop);
        d.pathLineTo(lx+5.4f*u,cy+3.2f*u);
        d.pathLineTo(lx+5.4f*u,shBot);
        d.pathStroke(c, false, t);

        // Secondary teammate (right-back)
        float rx=cx+4.4f*u;
        d.circle(rx,cy-3.2f*u,2.7f*u,c,16,t*.92f);
        d.pathLineTo(rx-.6f*u,cy+1.8f*u);
        d.pathLineTo(rx+2*u,cy+1.8f*u);
        d.pathLineTo(rx+4.4f*u,cy+3.6f*u);
        d.pathLineTo(rx+4.4f*u,shBot);
        d.pathStroke(c, false, t * 0.92f);
    }

    private static void drawFilter(FxDraw d, float cx, float cy, float u, float t, int c, float pixel) {
        float half=span(8*u,pixel), neck=span(2.2f*u,pixel);
        float topY=cy-half, neckY=cy+.5f*u;
        float leftTop=cx-half,rightTop=cx+half,leftNeck=cx-neck,rightNeck=cx+neck;
        float botLeft=cy+half,botRight=cy+half-2.5f*u;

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
        d.line(cx,cy-.8f*u,cx,cy+5*u,c,t*1.15f);
        float dotHalf=Math.max(.85f,t*.62f),dotY=cy-4*u;
        d.rectFilled(cx-dotHalf,dotY-dotHalf,cx+dotHalf,dotY+dotHalf,c,0);
    }

    private static void drawEmergency(FxDraw d, float cx, float cy, float u, float t, int c, float pixel) {
        float half=span(9*u,pixel),height=span(8*u,pixel),handle=span(3.6f*u,pixel);
        float boxTop=cy-span(5*u,pixel),boxBot=cy+height,left=cx-half,right=cx+half;
        // Medkit body + top handle.
        d.rect(left, boxTop, right, boxBot, c, 0.0f, t);
        d.pathLineTo(cx-handle,boxTop);
        d.pathLineTo(cx-handle,cy-height);
        d.pathLineTo(cx+handle,cy-height);
        d.pathLineTo(cx+handle,boxTop);
        d.pathStroke(c, false, t);
        // Centered tactical medical cross.
        float midX=cx, midY=(boxTop+boxBot)/2;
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

    private static void drawLock(FxDraw d, float cx, float cy, float u, float t, int c, float pixel) {
        float half=span(7*u,pixel),height=span(8.5f*u,pixel);
        float bodyTop=cy-span(u,pixel),bodyBot=cy+height;
        // Shackle arch (clean U-shape polyline).
        float shR=span(4.2f*u,pixel), archY=cy-height+shR;
        d.pathLineTo(cx-shR,bodyTop);
        for (int i = 0; i <= 10; i++) {
            double a = Math.PI + (Math.PI * i / 10.0);
            d.pathLineTo(cx + (float) Math.cos(a) * shR, archY + (float) Math.sin(a) * shR);
        }
        d.pathLineTo(cx+shR,bodyTop);
        d.pathStroke(c, false, t);
        // Padlock body + crisp keyhole stem.
        d.rect(cx-half,bodyTop,cx+half,bodyBot,c,0,t);
        float mid=(bodyTop+bodyBot)/2;
        d.line(cx,mid-1.7f*u,cx,mid+1.7f*u,c,t*1.15f);
    }

    private static void drawCheck(FxDraw d, float cx, float cy, float u, float t, int c) {
        d.pathLineTo(cx - 7.6f * u, cy + 0.3f * u);
        // Bevel the join so its miter cannot extend below the intended baseline.
        d.pathLineTo(cx - 2.5f * u, cy + 5.7f * u);
        d.pathLineTo(cx - 1.9f * u, cy + 5.7f * u);
        d.pathLineTo(cx + 7.6f * u, cy - 5.7f * u);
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
        float topY = cy - 3.1f * u;
        float botY = cy + 6.9f * u;
        float headX = cx + dir * 8.0f * u;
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

    private static void drawSave(FxDraw d, float cx, float cy, float u, float t, int c, float pixel) {
        float half=span(8*u,pixel),label=span(4.8f*u,pixel);
        float x1=cx-half,y1=cy-half,x2=cx+half,y2=cy+half;
        float cut = 3.6f * u;
        // Chamfered outer diskette contour.
        d.pathLineTo(x1, y1);
        d.pathLineTo(x2 - cut, y1);
        d.pathLineTo(x2, y1 + cut);
        d.pathLineTo(x2, y2);
        d.pathLineTo(x1, y2);
        d.pathStroke(c, true, t);
        // Top metal shutter + bottom label area.
        d.rect(cx-4.4f*u,y1,cx+2.8f*u,cy-2.6f*u,c,0,t*.9f);
        d.rect(cx-label,cy+1.6f*u,cx+label,y2,c,0,t*.9f);
    }

    private static void drawFolder(FxDraw d, float cx, float cy, float u, float t, int c, float pixel) {
        float half=span(8.8f*u,pixel),height=span(7.2f*u,pixel);
        float x1=cx-half,x2=cx+half,yTop=cy-height,yStep=cy-span(4.2f*u,pixel),yBot=cy+height;
        d.pathLineTo(x1, yTop);
        d.pathLineTo(cx-2.5f*u,yTop);
        d.pathLineTo(cx,yStep);
        d.pathLineTo(x2, yStep);
        d.pathLineTo(x2, yBot);
        d.pathLineTo(x1, yBot);
        d.pathStroke(c, true, t);
    }

    private static void drawTransfer(FxDraw d, float cx, float cy, float u, float t, int c, boolean exportUp, float pixel) {
        // Bottom open U-tray.
        float half=span(8*u,pixel);
        float x1=cx-half,x2=cx+half,trayTop=cy+2.2f*u,trayBot=cy+half;
        d.pathLineTo(x1, trayTop);
        d.pathLineTo(x1, trayBot);
        d.pathLineTo(x2, trayBot);
        d.pathLineTo(x2, trayTop);
        d.pathStroke(c, false, t);

        // Vertical arrow shaft + directional head.
        float xMid=cx,yTop=cy-half,yBot=cy+3.2f*u;
        d.line(xMid, yTop, xMid, yBot, c, t);
        if (!exportUp) d.line(xMid-t/2,yTop,xMid+t/2,yTop,c,t);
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
        d.pathLineTo(cx, cy + 8.8f * u);
        d.pathStroke(c, true, t);
        d.circle(cx, headY, 2.3f * u, c, 16, t * 0.92f);
    }

    private static void drawRecipeBook(FxDraw d, float cx, float cy, float u, float t, int c, float pixel) {
        float half=span(7.8f*u,pixel),height=span(8.6f*u,pixel);
        float x1=cx-half,x2=cx+half,y1=cy-height,y2=cy+height;
        float spine=cx-span(3.9f*u,pixel);
        // Book cover + bound spine line.
        d.rect(x1, y1, x2, y2, c, 0.0f, t);
        d.line(spine, y1, spine, y2, c, t * 0.95f);
        // Top-right bookmark tab + two ruled text lines.
        d.rectFilled(cx+1.6f*u,y1,cx+4.4f*u,cy-3.6f*u,c,0);
        d.line(cx-u,cy+.6f*u,cx+4.8f*u,cy+.6f*u,c,t*.85f);
        d.line(cx-u,cy+4*u,cx+3.2f*u,cy+4*u,c,t*.85f);
    }

    private static void drawCompass(FxDraw d, float cx, float cy, float u, float t, int c) {
        float r = 8.8f * u;
        d.circle(cx, cy, r, c, 28, t);
        // Crisp 4 cardinal calibration ticks on the inner bezel.
        float tickIn = r - 1.8f * u;
        float xMid=cx, yMid=cy;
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
