package io.github.xhthc.knoxquest.core;

import io.github.xhthc.knoxquest.editor.PackWriter;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Render-thread settings. The HUD position is a fraction of the free viewport. */
public final class ClientPrefs {
    public static final List<String> THEMES=List.of("ftb_tactile","knox_native","field_manual","tactical_slate");
    public static final List<Float> SCALES=List.of(.85f,1f,1.15f,1.25f);
    public static final List<String> LABELS=List.of("hover","auto","always"), EDGES=List.of("orthogonal","chevron","bezier","straight");
    public static final List<String> PATTERNS=List.of("none","grid","tile");
    public static final List<String> TOGGLE_KEYS=List.of("F9","K","J","F8","Home");
    public String toggleKey="F9";
    public boolean welcomeSeen, welcomeOpen;
    public void openWelcome(boolean manual) { welcomeOpen=manual || !welcomeSeen; }
    public boolean dismissWelcome() {
        if (!welcomeOpen) return false;
        welcomeOpen=false; welcomeSeen=true;
        return true;
    }
    public String withToggleKey(String text) { return text.replace("{key}",toggleKey); }
    public boolean showReplacedPacks, hideVanilla, allowInMainMenu=true;
    public static final List<String> NOTIFICATIONS=List.of("toast","chat","off"), HUD_MODES=List.of("full","titles_only","hidden");
    public String themePreset=THEMES.getFirst(), showLabelsMode="hover", edgeStyle=defaultEdge(themePreset), lang="AUTO";
    public static String defaultEdge(String preset) { return preset.equals("ftb_tactile")?"bezier":"orthogonal"; }
    public String language(String game) { return lang.equals("AUTO") ? (validLanguage(game)?game:"EN") : lang; }
    private static final java.util.regex.Pattern LANGUAGE=java.util.regex.Pattern.compile("[A-Z]{2,6}");
    private static final AtomicBoolean WARNED_LOAD = new AtomicBoolean();
    public static boolean validLanguage(String code) {
        return code!=null && !code.equals("AUTO") && LANGUAGE.matcher(code).matches() && !PackWriter.isReservedWindowsName(code);
    }
    public boolean canOpen(boolean inGame) { return inGame || allowInMainMenu; }
    public boolean menuEdit(boolean inGame,boolean client) { return !inGame && !client && allowInMainMenu; }
    public static String notice(boolean inGame,boolean client,boolean active,boolean ready) {
        if (!inGame) return "MainMenuPreview";
        if (!active) return client?"ServerMissing":"LocalSyncMissing";
        return ready?null:"EditorSync";
    }
    public String canvasPattern="none", notificationStyle="toast", pinnedHudMode="full";
    public String notifications(boolean multiplayer) { return !multiplayer && notificationStyle.equals("chat")?"toast":notificationStyle; }
    public float canvasOpacity=1, pinnedHudScale=1;
    public boolean pauseInSingleplayer, suppressAllAutoclaim;
    public float uiScale=1, x=.98f, y=.23f;
    public boolean sidebarPinned=true, reducedMotion;
    public boolean hudVisible() { return !pinnedHudMode.equals("hidden"); }
    public int autoPinLimit=5;
    public final Set<String> collapsedGroups=new TreeSet<>();

    public static ClientPrefs load(Path file, ClientPrefs defaults) {
        try {
            var m=MiniJson.parseObject(Files.readString(file));
            var p=new ClientPrefs();
            p.welcomeSeen=Boolean.TRUE.equals(m.get("welcomeSeen"));
            if (m.get("toggleKey") instanceof String key && TOGGLE_KEYS.contains(key)) p.toggleKey=key;
            p.showReplacedPacks=Boolean.TRUE.equals(m.get("showReplacedPacks"));
            p.hideVanilla=Boolean.TRUE.equals(m.get("hideVanilla"));
            p.allowInMainMenu=(boolean)m.getOrDefault("allowInMainMenu",true);
            var pos=m.containsKey("pinnedHudPos") ? (Map<?,?>)m.get("pinnedHudPos") : m;
            if (pos.containsKey("x") || pos.containsKey("y")) {
                p.x=((Number)pos.get("x")).floatValue(); p.y=((Number)pos.get("y")).floatValue();
            }
            boolean visible=(boolean)m.getOrDefault("pinnedHudVisible",m.getOrDefault("enabled",true));
            p.pinnedHudMode=(String)m.getOrDefault("pinnedHudMode",visible?"full":"hidden");
            p.pinnedHudScale=Math.clamp(((Number)m.getOrDefault("pinnedHudScale",1)).floatValue(),.75f,1.4f);
            p.notificationStyle=(String)m.getOrDefault("notificationStyle","toast");
            p.pauseInSingleplayer=(boolean)m.getOrDefault("pauseInSingleplayer",false);
            p.suppressAllAutoclaim=(boolean)m.getOrDefault("suppressAllAutoclaim",false);
            p.sidebarPinned=(boolean)m.getOrDefault("sidebarPinned",true);
            p.reducedMotion=(boolean)m.getOrDefault("reducedMotion",defaults.reducedMotion);
            String saved=(String)m.getOrDefault("themePreset",defaults.themePreset);
            p.themePreset=switch(saved) {
                case "blueprint" -> "tactical_slate";
                case "ftb_classic", "knox_atlas" -> "knox_native";
                default -> THEMES.contains(saved)?saved:defaults.themePreset;
            };
            p.showLabelsMode=(String)m.getOrDefault("showLabelsMode",p.showLabelsMode);
            p.canvasPattern=(String)m.getOrDefault("canvasPattern",p.canvasPattern);
            p.canvasOpacity=Math.clamp(((Number)m.getOrDefault("canvasOpacity",1)).floatValue(),.65f,1f);
            p.edgeStyle=(String)m.getOrDefault("edgeStyle",p.themePreset.equals(defaults.themePreset)?defaults.edgeStyle:defaultEdge(p.themePreset));
            if (saved.equals("ftb_classic") && p.edgeStyle.equals("bezier")) p.edgeStyle=defaultEdge(p.themePreset);
            p.lang=(String)m.getOrDefault("lang",defaults.lang);
            p.uiScale=((Number)m.getOrDefault("uiScale",1)).floatValue();
            Number limit=(Number)m.getOrDefault("autoPinLimit",5);
            p.autoPinLimit=limit.intValue();
            for (Object id:(Collection<?>)m.getOrDefault("collapsedGroups",defaults.collapsedGroups)) p.collapsedGroups.add((String)id);
            if (limit.doubleValue()==p.autoPinLimit && p.valid()) return p;
            throw new IllegalArgumentException("Invalid values");
        } catch (NoSuchFileException missing) {
            // The first launch has no preferences file yet.
        } catch (IOException | RuntimeException unreadable) {
            if (WARNED_LOAD.compareAndSet(false,true))
                System.err.println("[KnoxQuest] Cannot load prefs.json; using defaults ("+unreadable.getClass().getSimpleName()+").");
        }
        return defaults;
    }
    public static ClientPrefs load(Path file) { return load(file,new ClientPrefs()); }
    private boolean valid() {
        return x>=0 && x<=1 && y>=0 && y<=1 && THEMES.contains(themePreset) && SCALES.contains(uiScale)
                && LABELS.contains(showLabelsMode) && EDGES.contains(edgeStyle) && ("AUTO".equals(lang) || validLanguage(lang))
                && PATTERNS.contains(canvasPattern) && canvasOpacity>=.65f && canvasOpacity<=1
                && HUD_MODES.contains(pinnedHudMode) && pinnedHudScale>=.75f && pinnedHudScale<=1.4f && NOTIFICATIONS.contains(notificationStyle)
                && TOGGLE_KEYS.contains(toggleKey) && autoPinLimit>0 && collapsedGroups.stream().allMatch(id -> id.matches("[a-z0-9_]+"));
    }
    public void save(Path file) throws IOException {
        if (!valid()) throw new IllegalArgumentException("Invalid preferences");
        String groups=collapsedGroups.isEmpty()?"":"\""+String.join("\",\"",collapsedGroups)+"\"";
        String data="""
                {"themePreset":"%s","uiScale":%s,"sidebarPinned":%s,"collapsedGroups":[%s],
                 "showLabelsMode":"%s","edgeStyle":"%s","reducedMotion":%s,"lang":"%s","autoPinLimit":%s,
                 "canvasPattern":"%s","canvasOpacity":%s,"toggleKey":"%s","showReplacedPacks":%s,"hideVanilla":%s,
                 "pinnedHudPos":{"x":%s,"y":%s},"pinnedHudMode":"%s","pinnedHudScale":%s,"notificationStyle":"%s",
                 "pauseInSingleplayer":%s,"suppressAllAutoclaim":%s,"allowInMainMenu":%s,"welcomeSeen":%s}
                """.formatted(themePreset,uiScale,sidebarPinned,groups,showLabelsMode,edgeStyle,reducedMotion,lang,autoPinLimit,
                        canvasPattern,canvasOpacity,toggleKey,showReplacedPacks,hideVanilla,x,y,pinnedHudMode,pinnedHudScale,notificationStyle,pauseInSingleplayer,suppressAllAutoclaim,allowInMainMenu,welcomeSeen);
        Files.createDirectories(file.getParent());
        Path tmp=Files.createTempFile(file.getParent(),"prefs-",".tmp");
        try {
            Files.writeString(tmp,data);
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
