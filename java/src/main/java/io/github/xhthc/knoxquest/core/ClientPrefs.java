package io.github.xhthc.knoxquest.core;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Render-thread settings. The HUD position is a fraction of the free viewport. */
public final class ClientPrefs {
    public static final List<String> THEMES=List.of("knox_native","ftb_tactile","field_manual","tactical_slate");
    public static final List<Float> SCALES=List.of(.85f,1f,1.15f,1.25f);
    public static final List<String> LABELS=List.of("hover","auto","always"), EDGES=List.of("orthogonal","chevron","bezier","straight");
    public static final List<String> PATTERNS=List.of("none","grid","tile");
    public String themePreset=THEMES.getFirst(), showLabelsMode="hover", edgeStyle="orthogonal", lang="EN";
    public String canvasPattern="none";
    public float canvasOpacity=1;
    public float uiScale=1, x=.98f, y=.23f;
    public boolean sidebarPinned=true, reducedMotion, pinnedHudVisible=true;
    public int autoPinLimit=5;
    public final Set<String> collapsedGroups=new TreeSet<>();

    public static ClientPrefs load(Path file, ClientPrefs defaults) {
        try {
            var m=MiniJson.parseObject(Files.readString(file));
            var p=new ClientPrefs();
            var pos=m.containsKey("pinnedHudPos") ? (Map<?,?>)m.get("pinnedHudPos") : m;
            if (pos.containsKey("x") || pos.containsKey("y")) {
                p.x=((Number)pos.get("x")).floatValue(); p.y=((Number)pos.get("y")).floatValue();
            }
            p.pinnedHudVisible=(boolean)m.getOrDefault("pinnedHudVisible",m.getOrDefault("enabled",true));
            p.sidebarPinned=(boolean)m.getOrDefault("sidebarPinned",true);
            p.reducedMotion=(boolean)m.getOrDefault("reducedMotion",defaults.reducedMotion);
            String saved=(String)m.getOrDefault("themePreset",p.themePreset);
            p.themePreset=switch(saved) {
                case "blueprint" -> "tactical_slate";
                case "ftb_classic", "knox_atlas" -> "knox_native";
                default -> THEMES.contains(saved)?saved:p.themePreset;
            };
            p.showLabelsMode=(String)m.getOrDefault("showLabelsMode",p.showLabelsMode);
            p.canvasPattern=(String)m.getOrDefault("canvasPattern",p.canvasPattern);
            p.canvasOpacity=Math.clamp(((Number)m.getOrDefault("canvasOpacity",1)).floatValue(),.65f,1f);
            p.edgeStyle=(String)m.getOrDefault("edgeStyle",p.themePreset.equals("ftb_tactile")?"bezier":defaults.edgeStyle);
            if (saved.equals("ftb_classic") && p.edgeStyle.equals("bezier")) p.edgeStyle=defaults.edgeStyle;
            p.lang=(String)m.getOrDefault("lang",defaults.lang);
            p.uiScale=((Number)m.getOrDefault("uiScale",1)).floatValue();
            Number limit=(Number)m.getOrDefault("autoPinLimit",5);
            p.autoPinLimit=limit.intValue();
            for (Object id:(Collection<?>)m.getOrDefault("collapsedGroups",defaults.collapsedGroups)) p.collapsedGroups.add((String)id);
            if (limit.doubleValue()==p.autoPinLimit && p.valid()) return p;
        } catch (IOException | RuntimeException ignored) {
            // Corrupt local settings must not prevent opening the book.
        }
        return defaults;
    }
    public static ClientPrefs load(Path file) { return load(file,new ClientPrefs()); }
    private boolean valid() {
        return x>=0 && x<=1 && y>=0 && y<=1 && THEMES.contains(themePreset) && SCALES.contains(uiScale)
                && LABELS.contains(showLabelsMode) && EDGES.contains(edgeStyle) && Set.of("EN","RU").contains(lang)
                && PATTERNS.contains(canvasPattern) && canvasOpacity>=.65f && canvasOpacity<=1
                && autoPinLimit>0 && collapsedGroups.stream().allMatch(id -> id.matches("[a-z0-9_]+"));
    }
    public void save(Path file) throws IOException {
        if (!valid()) throw new IllegalArgumentException("Invalid preferences");
        String groups=collapsedGroups.isEmpty()?"":"\""+String.join("\",\"",collapsedGroups)+"\"";
        String data="""
                {"themePreset":"%s","uiScale":%s,"sidebarPinned":%s,"collapsedGroups":[%s],
                 "showLabelsMode":"%s","edgeStyle":"%s","reducedMotion":%s,"lang":"%s","autoPinLimit":%s,
                 "canvasPattern":"%s","canvasOpacity":%s,
                 "pinnedHudPos":{"x":%s,"y":%s},"pinnedHudVisible":%s}
                """.formatted(themePreset,uiScale,sidebarPinned,groups,showLabelsMode,edgeStyle,reducedMotion,lang,autoPinLimit,
                        canvasPattern,canvasOpacity,x,y,pinnedHudVisible);
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"prefs-",".tmp");
        try {
            Files.writeString(tmp,data);
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
