package io.github.xhthc.knoxquest.ui;

import imgui.*;
import imgui.flag.*;
import io.github.xhthc.knoxquest.core.*;
import io.github.xhthc.knoxquest.runtime.ItemTextureCache;
import java.nio.file.Path;
import java.io.IOException;
import java.util.*;
import static io.github.xhthc.knoxquest.core.QuestModel.*;
import static io.github.xhthc.knoxquest.core.QuestModel.QuestState.*;
import static java.lang.Math.*;

/** Atlas geometry is in logical window pixels. Only the host touches GLFW or GL state. */
final class FieldAtlas {
    private static final float TOP=42, RAIL=224, TAB=18, TAU=(float)(PI*2);
    private enum Panel { NONE, FILTER, SETTINGS, GUIDE, EMERGENCY, TEAMS }
    private Panel sheet=Panel.NONE;
    private final SnapshotStore store;
    private final ProgressStore intents;
    private final ItemTextureCache textures;
    private final GraphCamera camera = new GraphCamera();
    private Navigation navigation=new Navigation();
    private final ImVec2 measure = new ImVec2();
    private RenderSnapshot s;
    private Book book;
    private ThemeData theme;
    private Chapter chapter;
    private String selected, jump, focus, hint;
    private Camera goal;
    private Set<String> chain = Set.of(), matches = Set.of();
    private boolean rail=true, dev, reduced, blocked, click, editHud, moving, filtering, sidebarDrag;
    private String chapterQuery="", richText;
    private String teamEntry="";
    private float teamScroll;
    private double confirmDisband;
    private List<Markup.Span> spans=List.of();
    private int wing, wingOffset, emergencyOffset;
    private float railWidth=RAIL, fade, descScroll, descLimit, bodyScroll, bodyLimit;
    private double pinFeedback,confirmReset;
    private int wingRows;
    private ClientPrefs prefs=new ClientPrefs();
    private Map<String,Integer> palette;
    private boolean textInput,queued;
    private float pressX,pressY;
    private String previousTip;
    private double tipStart;
    private Node hovered;
    private Path prefsFile;
    private float dragX,dragY;
    boolean russian, dragging, searching, fit;
    private int searchOffset, drawn;
    private float railScroll, railLimit, dim, bump, wheel;
    private float w,h,left,right,cx,cy,mx,my,dt,ease,pulse;
    private int bg,panel,card,line,rim,ink,sub,muted,brass,green,blue;
    private ImDrawList d;
    private ImFont font;

    FieldAtlas(SnapshotStore store, ItemTextureCache textures) {
        this.store = store; this.intents = store; this.textures = textures;
    }

    boolean escape() {
        if (editHud) editHud=moving=false;
        else if (searching) closeSearch();
        else if (sheet!=Panel.NONE) sheet=Panel.NONE;
        else if (filtering) { filtering=false; chapterQuery=""; }
        else if (selected != null) visit(chapter,null);
        else return false;
        return true;
    }
    void find() { searching=true; filtering=editHud=moving=false; sheet=Panel.NONE; searchOffset=0; store.search(Filter.ALL, ""); }
    private void closeSearch() { searching = false; store.search(store.getSnapshot().filter(), ""); }
    void type(int cp) {
        if (Character.isISOControl(cp)) return;
        if (sheet==Panel.TEAMS) {
            if (!s.profile().owner().isEmpty() && !s.profile().leader()) return;
            if (teamEntry.length()+Character.charCount(cp)<=64) teamEntry+=Character.toString(cp);
            return;
        }
        if (filtering && chapterQuery.length()<40) { chapterQuery+=Character.toString(cp); railScroll=0; }
        if (!searching) return;
        var now = store.getSnapshot();
        if (now.query().length() < 60) store.search(now.filter(), now.query() + Character.toString(cp));
        searchOffset = 0;
    }
    void backspace() {
        if (sheet==Panel.TEAMS) {
            if (!teamEntry.isEmpty()) teamEntry=teamEntry.substring(0,teamEntry.offsetByCodePoints(teamEntry.length(),-1));
            return;
        }
        if (filtering) {
            if (!chapterQuery.isEmpty()) chapterQuery=chapterQuery.substring(0,chapterQuery.offsetByCodePoints(chapterQuery.length(),-1));
            return;
        }
        if (!searching) { history(false); return; }
        var now = store.getSnapshot(); String q = now.query();
        if (!q.isEmpty()) store.search(now.filter(), q.substring(0,q.offsetByCodePoints(q.length(),-1)));
        searchOffset = 0;
    }
    void enter() {
        if (sheet==Panel.TEAMS) {
            if (s.profile().owner().isEmpty()) submitTeam("team_create");
            else if (s.profile().leader()) submitTeam("team_invite");
            return;
        }
        if (!searching) return;
        var hits = store.getSnapshot().results();
        if (searchOffset < hits.size()) select(hits.get(searchOffset));
    }
    float scale() { return prefs.uiScale; }
    void press(float x,float y) { queued=true; pressX=x; pressY=y; }
    boolean canPan() { return GraphCamera.canPan(textInput,searching || filtering) && !editHud && sheet==Panel.NONE && selected==null; }
    void pan(int dx, int dy) {
        if (dx != 0 || dy != 0) { goal = null; camera.panByScreenDelta(dx*dt*510, dy*dt*510); }
    }
    private void select(String id) {
        if (!store.getSnapshot().visible().contains(id)) return;
        for (var c:book.chapters()) if (c.id().equals(book.quests().get(id).chapterId())) { visit(c,id); return; }
    }
    void history(boolean forward) {
        if (searching || editHud || sheet!=Panel.NONE) return;
        Navigation.Page page;
        while ((page=forward?navigation.goForward():navigation.goBack())!=null) {
            for (var c:book.chapters()) if (c.id().equals(page.chapter()) && shown(c)
                    && (page.quest()==null || s.visible().contains(page.quest()))) {
                open(c,page.quest()); return;
            }
        }
    }
    private void visit(Chapter c,String id) {
        navigation.visit(c.id(),id);
        open(c,id);
    }
    private void open(Chapter c,String id) {
        if (searching) closeSearch();
        if (id!=null) {
            store.search(Filter.ALL, "");
            if (book.quests().get(id).tasks().stream().anyMatch(t -> t.type()==TaskType.ITEM || t.type()==TaskType.FLUID)) store.inspect(id);
        }
        confirmReset=0;
        if (chapter!=c) switchTo(c);
        if (id!=null && prefs.collapsedGroups.remove(c.groupId())) savePrefs();
        selected=jump=id; wing=wingOffset=0; bodyScroll=bodyLimit=descScroll=descLimit=0;
        filtering=false; chapterQuery="";
    }
    private void switchTo(Chapter c) {
        if (chapter != null) store.remember(chapter.id(),camera.position());
        fade=chapter==null || reduced?0:1;
        chapter = c; goal = null; dragging = false; selected=jump=focus=null; dim=0;
        if (c == null) return;
        Camera saved = store.getSnapshot().cameras().get(c.id());
        fit = saved == null;
        if (!fit) camera.approach(saved,1);
    }
    private boolean shown(Chapter c) {
        if (!c.hideUntilUnlocked()) return true;
        for (var n : c.nodes()) if (!n.link() && s.visible().contains(n.quest().id())) return true;
        return false;
    }
    private void update(RenderSnapshot snap) {
        if (s == null || s.results() != snap.results()) matches = Set.copyOf(snap.results());
        if (sheet==Panel.TEAMS && (!s.profile().user().equals(snap.profile().user()) || !s.profile().owner().equals(snap.profile().owner()))) {
            teamEntry=""; teamScroll=0; confirmDisband=0;
        }
        s = snap;
        if (book!=s.book()) {
            book=s.book(); theme=book.theme(); focus=null; navigation=new Navigation();
            if (chapter != null) chapter = book.chapters().stream().filter(c -> c.id().equals(chapter.id())).findFirst().orElse(null);
            if (chapter!=null) navigation.visit(chapter.id(),selected);
        }
        reduced=prefs.reducedMotion; rail=prefs.sidebarPinned;
        if (palette!=theme.presets().get(prefs.themePreset)) {
            palette=theme.presets().get(prefs.themePreset);
            bg = color("canvas_bg"); panel = color("panel_bg"); card = color("panel_elevated");
            line = color("border_subtle"); rim = color("border_strong"); ink = color("text_primary");
            sub = color("text_secondary"); muted = color("text_muted"); brass = color("accent_primary");
            green = color("state_completed"); blue = color("state_available");
        }
        if (selected!=null && (!s.visible().contains(selected) || chapter==null || !book.quests().get(selected).chapterId().equals(chapter.id()))) selected=jump=null;
        if (sheet==Panel.EMERGENCY && book.emergency().isEmpty()) sheet=Panel.NONE;
        if (sheet==Panel.TEAMS && (!store.active() || s.profile().user().isEmpty())) sheet=Panel.NONE;
        if (chapter == null || !shown(chapter)) {
            switchTo(book.chapters().stream().filter(this::shown).findFirst().orElse(null));
            if (chapter!=null) navigation.visit(chapter.id(),null);
        }
    }

    void draw(RenderSnapshot snap, float wheel, boolean dev, String fontName, float ms, int before, int after) {
        update(snap);
        var io = ImGui.getIO();
        w = io.getDisplaySizeX(); h = io.getDisplaySizeY(); dt = min(.08f,io.getDeltaTime());
        this.dev = dev; this.wheel = wheel;
        textInput=io.getWantTextInput();
        mx=queued?pressX:ImGui.getMousePosX(); my=queued?pressY:ImGui.getMousePosY(); click=queued; queued=false;
        ease = reduced ? 1 : 1-(float)exp(-dt*17);
        pulse = reduced ? .7f : .5f+.5f*(float)sin(ImGui.getTime()*TAU*theme.pulseHz());
        left=rail?RAIL:0; right=w; cx=(left+w)/2; cy=(TOP+h)/2;
        boolean expand=rail || filtering || sidebarDrag || (mx>=0 && mx<railWidth+2 && my>=TOP && !dragging);
        railWidth=rail?RAIL:railWidth+((expand?RAIL:TAB)-railWidth)*ease;
        if (railWidth<TAB+.5f) railWidth=TAB;
        if (railWidth>RAIL-.5f) railWidth=RAIL;
        if (click && (mx>=railWidth || my<TOP)) filtering=false;
        ImGui.setNextWindowPos(0,0,ImGuiCond.Always);
        ImGui.setNextWindowSize(w,h,ImGuiCond.Always);
        int flags = ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoCollapse
                | ImGuiWindowFlags.NoMove | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.NoScrollWithMouse | ImGuiWindowFlags.NoBackground;
        ImGui.begin("##KnoxFieldAtlas",flags);
        try {
            d = ImGui.getWindowDrawList(); font = ImGui.getFont();
            d.pushClipRect(0,0,w,h,false);
            d.addRectFilled(0,0,w,h,bg | 0xff000000);
            hint=null;
            boolean covered=searching || sheet!=Panel.NONE || editHud;
            blocked=covered || selected!=null && (mx>=railWidth || overQuest());
            d.channelsSplit(2);
            d.channelsSetCurrent(1);
            sidebar();
            d.channelsSetCurrent(0);
            blocked=covered || selected!=null || mx<railWidth;
            if (chapter != null) graph();
            else text(30,TOP+30,sub,ui("Empty"));
            d.channelsMerge();
            blocked=covered;
            if (selected!=null) modal(book.quests().get(selected));
            blocked=editHud;
            commands();
            if (searching) searchBox();
            else if (sheet!=Panel.NONE) popover();
            blocked=false;
            if (!Objects.equals(previousTip,hint)) { previousTip=hint; tipStart=ImGui.getTime(); }
            if (hint!=null && ImGui.getTime()-tipStart>=.14) tooltip(hint);
            if (dev) {
                box(left+8,h-43, min(520,right-left-16),34,panel,brass,5);
                text(left+16,h-35,brass,"[DEV] " + fontName + "   FBO " + before+"/"+after+"   " + round(ms*100)/100f
                        + " ms   " + drawn+"/"+book.quests().size());
            }
            if (!s.errors().isEmpty()) text(16,TOP+5,color("warning"),ui("Error")+"  "+s.errors().getFirst());
            d.popClipRect();
        } finally { ImGui.end(); }
    }

    private int color(String token) { return palette.getOrDefault(token,0xff808080); }
    private String tr(String key) {
        String text=book.tr(key,russian);
        if (!text.isEmpty() && text.equals(key)) {
            try {
                String translated=zombie.core.Translator.getTextOrNull(key);
                if (translated!=null) return translated;
            } catch (RuntimeException | LinkageError unavailable) { return key; }
        }
        return text;
    }
    private String ui(String key) { return tr("IGUI_KnoxQuest_"+key); }
    private int stateColor(QuestState state) {
        return switch (state) {
            case LOCKED -> color("state_locked"); case AVAILABLE -> blue; case IN_PROGRESS -> color("state_in_progress");
            case COMPLETE_UNCLAIMED -> color("state_claimable"); case CLAIMED -> green;
        };
    }
    private static float clamp(float x, float lo, float hi) { return max(lo,min(hi,x)); }
    private boolean hit(float x,float y,float width,float height) {
        return !blocked && mx>=x && mx<x+width && my>=y && my<y+height;
    }
    private boolean pressed(boolean hover) {
        if (!hover || !click) return false;
        click = false; return true;
    }
    private float width(String value) { ImGui.calcTextSize(measure,value); return measure.x; }
    private String shorten(String text,float max) {
        if (width(text) <= max) return text;
        if (max < 16) return "";
        int end = text.length();
        while (end > 0 && width(text.substring(0,end)) > max-15) end = text.offsetByCodePoints(end,-1);
        return text.substring(0,end)+"…";
    }
    private void text(float x,float y,int col,String value) { d.addText(round(x),round(y),col,value); }
    private void small(float x,float y,int col,String value) { d.addText(font,theme.labelSizePx(),round(x),round(y),col,value); }
    private void box(float x,float y,float width,float height,int fill,int stroke,float r) {
        d.addRectFilled(x,y,x+width,y+height,fill,r);
        d.addRect(x,y,x+width,y+height,stroke,r);
    }
    private boolean button(float x,float y,float width,float height,String value,boolean active,boolean enabled) {
        boolean hover = enabled && hit(x,y,width,height), down = hover && ImGui.isMouseDown(0);
        float top = y + (down ? 1 : hover ? -1 : 0);
        int fill = !enabled ? panel : down ? rim : active ? brass : hover ? line : card;
        box(x,top,width,height,fill,!enabled ? rim : hover ? ink : active ? brass : rim,6);
        if (!value.isEmpty()) {
            String label = shorten(value,width-8);
            text(x+(width-width(label))/2,top+(height-ImGui.getFontSize())/2,!enabled ? sub : active && !down ? bg : ink,label);
        }
        return pressed(hover);
    }
    private void bar(float x,float y,float width,float fraction,int tint) {
        d.addRectFilled(x,y,x+width,y+2,rim);
        if (fraction > 0) d.addRectFilled(x,y,x+width*min(fraction,1),y+2,tint);
    }
    private void icon(String item,float x,float y,float size,int alpha) {
        var tex = textures.get(item);
        float r = size/2;
        if (tex != null) d.addImage(tex.texId,x-r,y-r,x+r,y+r,tex.u0,tex.v0,tex.u1,tex.v1,withAlpha(-1,alpha));
        else {
            d.addCircle(x,y,r*.58f,withAlpha(sub,alpha),6,1.5f);
            d.addCircleFilled(x,y,r*.2f,withAlpha(brass,alpha));
        }
    }
    private void commands() {
        d.addRectFilled(0,0,w,TOP,panel); d.addLine(0,TOP-1,w,TOP-1,rim);
        if (tool(8,"Sidebar",rail,true)) { prefs.sidebarPinned=!rail; savePrefs(); fit=true; }
        if (tool(51,"Back",false,navigation.canBack())) history(false);
        if (tool(86,"Forward",false,navigation.canForward())) history(true);
        d.addLine(129,10,129,32,line);
        float x=w-41;
        if (tool(x,"Close",false,true)) KnoxQuestOverlay.setOpen(false);
        if (tool(x-=39,"Guide",sheet==Panel.GUIDE,true)) toggle(Panel.GUIDE);
        if (tool(x-=37,"Settings",sheet==Panel.SETTINGS,true)) toggle(Panel.SETTINGS);
        if (tool(x-=37,"Filter",sheet==Panel.FILTER,true)) toggle(Panel.FILTER);
        if (s.filter()!=Filter.ALL) d.addCircleFilled(x+29,9,4,gold());
        if (tool(x-=37,"Search",searching,true)) { if (searching) closeSearch(); else find(); }
        if (tool(x-=37,"SmartPin",false,chapter!=null)) { store.smartPin(chapter,prefs.autoPinLimit); pinFeedback=ImGui.getTime()+1.6; }
        if (tool(x-=37,"Teams",sheet==Panel.TEAMS,store.active() && !s.profile().user().isEmpty())) {
            toggle(Panel.TEAMS); teamEntry=""; teamScroll=0; confirmDisband=0;
        }
        if (!s.profile().invites().isEmpty()) small(x+25,4,gold(),Integer.toString(s.profile().invites().size()));
        if (ImGui.getTime()<pinFeedback) hint=ui("Pinned")+"   "+s.pinnedQuestIds().size();
        boolean ready=store.active() && s.claimable()>0;
        String label=ui("ClaimAll"), count=String.valueOf(s.claimable());
        float pill=width(label)+46+(ready?width(count)+21:0);
        x-=pill+10;
        boolean hover=hit(x,6,pill,30);
        box(x,6,pill,30,ready?gold():card,hover?ink:ready?gold():rim,14);
        int tint=ready?bg:sub;
        glyph("ClaimAll",x+18,21,tint); text(x+34,13,tint,label);
        if (ready) {
            box(x+pill-21-width(count),11,width(count)+15,20,bg,bg,10);
            small(x+pill-13-width(count),14,gold(),count);
            if (pressed(hover)) intents.claimAll();
        }
        if (hover) hint=ui("CollectTip");
        if (!store.active()) {
            String notice=ui(zombie.network.GameClient.client?"ServerMissing":"Preview");
            small(146,14,brass,shorten(notice,(x-156)*ImGui.getFontSize()/theme.labelSizePx()));
            if (hit(139,0,x-145,TOP)) hint=notice;
        } else if (chapter!=null) {
            icon(chapter.icon(),154,21,23,255);
            String title=shorten(tr(chapter.titleKey()),x-194);
            text(174,13,ink,title);
            float start=188+width(title);
            if (x-start>90) for (var g:book.groups()) if (g.id().equals(chapter.groupId()))
                small(start,14,muted,shorten("/   "+tr(g.titleKey()),x-start-8));
        }
    }
    private int gold() { return color("state_claimable"); }
    private void toggle(Panel p) {
        if (searching) closeSearch();
        sheet=sheet==p?Panel.NONE:p;
        filtering=false;
    }
    private boolean tool(float x,String name,boolean active,boolean enabled) {
        boolean hover=hit(x,5,33,32);
        if (hover || active) box(x,5,33,32,hover?line:card,active?brass:rim,6);
        glyph(name,x+16.5f,21,enabled?(active?brass:ink):rim);
        if (hover) hint=ui(name)+(name.equals("Search")?"   Ctrl+F":name.equals("Back")?"   Backspace":"");
        return enabled && pressed(hover);
    }
    private void glyph(String name,float x,float y,int c) {
        switch (name) {
            case "Sidebar" -> {
                d.addRect(x-9,y-7,x+9,y+7,c,2,0,1.6f); d.addLine(x-3,y-7,x-3,y+7,c,1.6f);
                if (rail) d.addRectFilled(x-7,y-5,x-5,y+5,c);
            }
            case "Back","Forward" -> {
                float a=name.equals("Back")?-1:1;
                d.addLine(x-7,y,x+7,y,c,1.8f); d.addLine(x+a,y-6,x+7*a,y,c,1.8f); d.addLine(x+a,y+6,x+7*a,y,c,1.8f);
            }
            case "Search" -> { d.addCircle(x-2,y-2,6,c,24,1.8f); d.addLine(x+2,y+2,x+8,y+8,c,2); }
            case "Filter" -> { for(int i=0;i<3;i++) d.addLine(x-9+3*i,y-5+5*i,x+9-3*i,y-5+5*i,c,2); }
            case "Teams" -> {
                for (int sign=-1;sign<=1;sign+=2) {
                    float center=x+sign*5;
                    d.addCircle(center,y-4,3,c,16,1.5f);
                    d.addRect(center-4,y+2,center+4,y+8,c,2,0,1.5f);
                }
            }
            case "Settings" -> {
                d.addCircle(x,y,6.8f,c,22,2); d.addCircle(x,y,2.4f,c,18,1.6f);
                for(int i=0;i<8;i++) { float a=(float)cos(i*TAU/8),b=(float)sin(i*TAU/8); d.addLine(x+a*6,y+b*6,x+a*9.5f,y+b*9.5f,c,2.6f); }
            }
            case "SmartPin" -> {
                d.addLine(x-2,y-8,x+8,y+2,c,1.8f); d.addLine(x-1,y-6,x-5,y-2,c,1.8f); d.addLine(x+6,y+1,x+2,y+5,c,1.8f);
                d.addLine(x-7,y-3,x+3,y+7,c,2); d.addLine(x-2,y+2,x-8,y+8,c,1.6f);
            }
            case "ClaimAll" -> {
                d.addRect(x-7,y-2,x+7,y+7,c,1,0,1.5f); d.addRect(x-8,y-4,x+8,y,c,1,0,1.5f);
                d.addLine(x,y-4,x,y+7,c,1.5f); d.addCircle(x-2.5f,y-6,2.5f,c,14,1.4f); d.addCircle(x+2.5f,y-6,2.5f,c,14,1.4f);
            }
            case "Guide" -> { d.addCircle(x,y,9,c,28,1.5f); text(x-width("?")/2,y-8,c,"?"); }
            case "Close" -> { d.addLine(x-6,y-6,x+6,y+6,c,1.8f); d.addLine(x-6,y+6,x+6,y-6,c,1.8f); }
        }
    }
    private void sidebar() {
        if (railWidth==TAB) {
            d.addRectFilled(0,TOP,TAB,h,panel); d.addLine(TAB,TOP,TAB,h,rim);
            d.addLine(6,cy-6,12,cy,sub,2); d.addLine(12,cy,6,cy+6,sub,2); return;
        }
        float x=railWidth-RAIL;
        if (!rail) d.addRectFilled(railWidth,TOP,railWidth+6,h,withAlpha(0,60));
        d.addRectFilled(x,TOP,railWidth,h,panel); d.addLine(railWidth-1,TOP,railWidth-1,h,line);
        boolean many=book.chapters().size()>8;
        float top=TOP+(many?48:6),bottom=h-64;
        if (many) {
            box(x+10,TOP+9,204,30,bg,filtering?blue:rim,5); glyph("Search",x+27,TOP+24,muted);
            small(x+44,TOP+17,filtering?ink:sub,chapterQuery.isEmpty()&&!filtering?ui("FindChapter"):shorten(chapterQuery,143)+(filtering?"|":""));
            if (!chapterQuery.isEmpty()) glyph("Close",x+199,TOP+24,muted);
            if (pressed(hit(x+10,TOP+9,204,30))) {
                filtering=mx<x+184;
                if (!filtering) chapterQuery="";
                railScroll=0;
            }
        } else { filtering=false; chapterQuery=""; }
        boolean inside=hit(x,top,RAIL,bottom-top);
        if (inside) railScroll=clamp(railScroll-wheel*46,0,railLimit);
        if (railLimit>0 && pressed(inside && mx>=railWidth-9)) sidebarDrag=true;
        if (sidebarDrag) {
            float track=bottom-top, thumb=max(22,track*track/(track+railLimit));
            railScroll=railLimit*clamp((my-top-thumb/2)/(track-thumb),0,1);
            sidebarDrag=ImGui.isMouseDown(0);
        }
        d.pushClipRect(x,top,railWidth,bottom,true);
        float y=top-railScroll;
        int done=0,total=0;
        String query=chapterQuery.toLowerCase(Locale.ROOT);
        String pack=null;
        for (var group:book.groups()) {
            boolean closed=prefs.collapsedGroups.contains(group.id()) && query.isEmpty();
            boolean header=false;
            for (var c:book.chapters()) if (c.groupId().equals(group.id())) {
                var count=s.counts().get(c.id());
                if (chapter==c) pack=group.packId();
                if (!shown(c) || !tr(c.titleKey()).toLowerCase(Locale.ROOT).contains(query)) continue;
                if (!header) {
                    int tint=group.accent();
                    boolean hover=inside && hit(x,y,RAIL,32);
                    if (hover) d.addRectFilled(x+6,y,x+RAIL-7,y+32,card,4);
                    if (pressed(hover) && query.isEmpty()) {
                        if (!prefs.collapsedGroups.remove(group.id())) prefs.collapsedGroups.add(group.id());
                        savePrefs(); closed=!closed;
                    }
                    if (closed) d.addTriangleFilled(x+15,y+11,x+22,y+16,x+15,y+21,tint);
                    else d.addTriangleFilled(x+13,y+13,x+23,y+13,x+18,y+20,tint);
                    small(x+32,y+9,tint,shorten(tr(group.titleKey()).toUpperCase(Locale.ROOT),186));
                    y+=32; header=true;
                }
                if (closed) continue;
                boolean hover=inside && hit(x,y,RAIL,46);
                if (pressed(hover)) visit(c,null);
                boolean active=chapter==c;
                if (active || hover) d.addRectFilled(x+6,y+1,x+RAIL-8,y+44,hover?line:card,5);
                if (active) d.addRectFilled(x+6,y+4,x+9,y+41,brass,2);
                String ratio=count.done()+"/"+count.total();
                float tx=x+202-width(ratio)*.9f;
                if (y+46>top && y<bottom) {
                    icon(c.icon(),x+28,y+20,20,255);
                    text(x+45,y+11,active?ink:sub,shorten(tr(c.titleKey()),tx-x-51));
                    small(tx,y+12,sub,ratio);
                    if (count.ready()>0) d.addCircleFilled(x+208,y+19,3+pulse,gold());
                    bar(x+45,y+35,157,(float)count.done()/max(1,count.total()),green);
                }
                y+=46;
            }
            if (header) y+=9;
        }
        railLimit=max(0,y+railScroll-bottom); railScroll=min(railScroll,railLimit);
        scrollbar(railWidth-5,top,bottom-top,railScroll,railLimit); d.popClipRect();
        for (var group:book.groups()) if (group.packId().equals(pack)) for (var c:book.chapters()) if (c.groupId().equals(group.id())) {
            var count=s.counts().get(c.id()); done+=count.done(); total+=count.total();
        }
        d.addLine(x,bottom,railWidth,bottom,line);
        float fraction=(float)done/max(1,total);
        small(x+16,bottom+13,sub,ui("Progress")); String pct=round(100*fraction)+"%";
        text(x+207-width(pct),bottom+12,ink,pct); progress(x+16,bottom+39,191,fraction,green);
    }
    private void progress(float x,float y,float width,float fraction,int tint) {
        d.addRectFilled(x,y,x+width,y+6,bg,3);
        if (fraction>0) d.addRectFilled(x,y,x+width*min(fraction,1),y+6,tint,3);
    }
    private void scrollbar(float x,float y,float height,float pos,float limit) {
        if (limit<=0) return;
        float thumb=max(22,height*height/(height+limit)), top=y+(height-thumb)*pos/limit;
        d.addRectFilled(x,y,x+3,y+height,bg,2); d.addRectFilled(x,top,x+3,top+thumb,muted,2);
    }
    private void surface(float x,float y,float width,float height) {
        for (int i=4;i>0;i--) d.addRectFilled(x-i*3,y-i*2,x+width+i*3,y+height+i*4,withAlpha(0,32),12);
        box(x,y,width,height,panel,rim,10);
    }
    private void heading(float x,float y,String title) { d.addText(font,theme.titleSizePx(),round(x),round(y),ink,title); }
    private String chapterTitle(String id) {
        for (var c:book.chapters()) if (c.id().equals(id)) return tr(c.titleKey());
        return "";
    }
    private void searchBox() {
        int rows=min(8,s.results().size());
        float x=w/2-285,y=TOP+49,height=95+max(1,rows)*44;
        d.addRectFilled(0,TOP,w,h,withAlpha(bg,148)); surface(x,y,570,height);
        glyph("Search",x+28,y+27,blue); text(x+51,y+19,ink,s.query().isEmpty()?ui("SearchHint"):shorten(s.query(),425)+"|");
        small(x+514,y+20,sub,Integer.toString(s.results().size())); d.addLine(x,y+53,x+570,y+53,line);
        searchOffset=(int)clamp(searchOffset-wheel,0,s.results().size()-rows);
        if (pressed(my>=TOP && !hit(x,y,570,height))) { closeSearch(); return; }
        if (rows==0) text(x+20,y+73,muted,ui("NoResults"));
        for (int i=0;i<rows;i++) {
            Quest q=book.quests().get(s.results().get(i+searchOffset)); float top=y+60+i*44;
            boolean hover=hit(x+9,top,552,42);
            if (hover || i==0) d.addRectFilled(x+9,top,x+561,top+42,hover?line:card,5);
            if (i==0) d.addRectFilled(x+9,top+5,x+12,top+37,blue,2);
            icon(q.icon(),x+34,top+21,24,255); text(x+57,top+13,ink,shorten(tr(q.titleKey()),276));
            small(x+343,top+14,sub,shorten(chapterTitle(q.chapterId()),183));
            d.addCircleFilled(x+541,top+21,4,stateColor(s.state(q.id())));
            if (pressed(hover)) { select(q.id()); break; }
        }
        small(x+20,y+height-26,muted,ui("SearchKeys"));
    }
    private void popover() {
        float x=w-398,y=TOP+10,width=386,height=book.emergency().isEmpty()?421:462;
        int rows=max(1,min(6,(int)((h-y-112)/64)));
        if (sheet==Panel.FILTER) { x=w-327; width=216; height=214; }
        if (sheet==Panel.GUIDE) { width=604; height=454; x=(w-width)/2; y=(h+TOP-height)/2; d.addRectFilled(0,TOP,w,h,withAlpha(bg,155)); }
        if (sheet==Panel.EMERGENCY) { width=460; x=w-width-12; height=106+min(book.emergency().size(),rows)*64; }
        if (sheet==Panel.TEAMS) { width=min(556,w-24); height=min(488,h-TOP-24); x=(w-width)/2; y=(h+TOP-height)/2; d.addRectFilled(0,TOP,w,h,withAlpha(bg,155)); }
        if (pressed(my>=TOP && !hit(x,y,width,height))) { sheet=Panel.NONE; return; }
        surface(x,y,width,height);
        heading(x+18,y+15,ui(switch(sheet){case SETTINGS->"Settings";case GUIDE->"Guide";case FILTER->"Filter";case TEAMS->"Teams";default->"Emergency";}));
        if (button(x+width-43,y+10,30,29,"×",false,true)) { sheet=Panel.NONE; return; }
        x+=17; y+=53; width-=34;
        switch(sheet) {
            case FILTER -> {
                for (Filter f:Filter.values()) {
                    boolean hover=hit(x,y,width,30);
                    if (hover || f==s.filter()) d.addRectFilled(x,y,x+width,y+30,hover?line:card,4);
                    text(x+12,y+7,ink,ui(f.name()));
                    if (f==s.filter()) d.addCircleFilled(x+width-12,y+15,4,brass);
                    if (pressed(hover)) { store.search(f,""); sheet=Panel.NONE; }
                    y+=30;
                }
            }
            case SETTINGS -> settings(x,y,width);
            case GUIDE -> guide(x,y,width);
            case TEAMS -> teams(x,y,width,height-70);
            case EMERGENCY -> {
                boolean live=store.active() && !s.profile().user().isEmpty();
                var items=book.emergency(); emergencyOffset=(int)clamp(emergencyOffset-wheel,0,max(0,items.size()-rows));
                scrollbar(x+width+6,y,rows*64,emergencyOffset*64,(items.size()-rows)*64);
                for (int i=emergencyOffset;i<min(items.size(),emergencyOffset+rows);i++) {
                    var item=items.get(i);
                    var key=item.packId()+":"+item.id();
                    int remaining=s.remaining("e:"+key,System.nanoTime());
                    box(x,y,width,57,card,line,3); icon(item.item(),x+27,y+28,32,255);
                    String label=tr(item.labelKey())+"  ×"+item.count();
                    text(x+54,y+9,ink,shorten(label,width-201));
                    if (hit(x,y,width-140,57)) hint=label;
                    small(x+54,y+32,sub,ui("Cooldown")+"  "+duration(item.cooldownSeconds()));
                    if (button(x+width-139,y+12,130,33,remaining>0?countdown(remaining):ui("Take"),false,live && remaining==0))
                        store.action("claim_emergency_item",key);
                    y+=64;
                }
                if (!live) small(x,y+8,muted,ui("Preview"));
            }
            default -> {}
        }
    }
    private void submitTeam(String command) {
        if (!teamEntry.isBlank()) { store.action(command,teamEntry.strip()); teamEntry=""; }
    }
    private void teams(float x,float y,float width,float height) {
        var profile=s.profile();
        boolean joined=!profile.owner().isEmpty(), leader=profile.leader();
        float bottom=y+height, end=x+width;
        if (joined) {
            box(x,y+6,18,18,parseHexAbgr(profile.color(),brass),ink,2);
            text(x+28,y+7,ink,shorten(profile.name(),width-207));
            if (hit(x,y,width-174,32)) hint=profile.name();
            boolean confirm=leader && ImGui.getTime()<confirmDisband;
            if (button(end-172,y,172,31,ui(leader?confirm?"DisbandConfirm":"Disband":"Leave"),false,true)) {
                if (leader && !confirm) confirmDisband=ImGui.getTime()+3;
                else { store.action("team_leave",""); confirmDisband=0; teamEntry=""; }
            }
            y+=40;
        }
        if (!joined || leader) {
            float field=width-(leader?260:130);
            box(x,y,field,32,bg,brass,2);
            String value=teamEntry.isEmpty()?ui(leader?"TeamEntry":"TeamName"):teamEntry+"|";
            d.pushClipRect(x+7,y,x+field-7,y+32,true);
            text(x+8+min(0,field-16-width(value)),y+7,teamEntry.isEmpty()?sub:ink,value);
            d.popClipRect();
            if (button(end-122,y,122,32,ui(leader?"Invite":"Create"),false,!teamEntry.isBlank()))
                submitTeam(leader?"team_invite":"team_create");
            if (leader && button(end-252,y,122,32,ui("Rename"),false,!teamEntry.isBlank())) submitTeam("team_rename");
            y+=40;
            if (leader) {
                if (button(x,y,236,32,ui("InviteSafehouse"),false,zombie.network.GameClient.client)) store.action("team_invite_safehouse","");
                text(x+250,y+8,sub,ui("TeamColor"));
                float bx=end-180;
                for (String hex:List.of("#D4AC68","#89C3F2","#8DD49D","#D58678","#C5ADFA")) {
                    boolean hover=hit(bx,y,32,32);
                    box(bx,y,32,32,parseHexAbgr(hex,brass),hover?ink:rim,2);
                    if (profile.color().equalsIgnoreCase(hex)) d.addRect(bx+4,y+4,bx+28,y+28,bg,1,0,2);
                    if (hover) hint=hex;
                    if (pressed(hover)) store.action("team_color",hex);
                    bx+=37;
                }
                y+=42;
            }
        }
        float top=y;
        int rows=profile.invites().size()+profile.members().size()+profile.titles().size()+2;
        float limit=max(0,rows*36-(bottom-top));
        teamScroll=clamp(teamScroll-wheel*36,0,limit);
        scrollbar(end+6,top,bottom-top,teamScroll,limit);
        blocked=!hit(x,top,width,bottom-top);
        d.pushClipRect(x,top,end,bottom,true);
        y-=teamScroll;
        for (var invite:profile.invites().entrySet()) {
            text(x,y+7,ink,shorten(ui("Invitation")+"  "+invite.getValue(),width-228));
            if (hit(x,y,width-228,31)) hint=invite.getValue();
            if (button(end-218,y,104,31,ui("Accept"),false,!joined)) store.action("team_accept",invite.getKey());
            if (button(end-106,y,106,31,ui("Decline"),false,true)) store.action("team_decline",invite.getKey());
            y+=36;
        }
        for (String member:profile.members()) {
            boolean owner=member.equals(profile.owner());
            text(x,y+7,ink,shorten(member,width-158));
            if (hit(x,y,width-152,31)) hint=member;
            if (owner) text(end-width(ui("Owner")),y+7,brass,ui("Owner"));
            else if (leader && button(end-148,y,148,31,ui("Kick"),false,true)) store.action("team_kick",member);
            y+=36;
        }
        section(x,y+8,ui("ActiveTitle"),width); y+=36;
        for (int i=-1;i<profile.titles().size();i++) {
            String title=i<0?"":profile.titles().get(i), label=i<0?ui("NoTitle"):book.title(title,russian);
            if (button(x,y,width,31,label,title.equals(profile.title()),true)) store.action("select_title",title);
            if (hit(x,y,width,31)) hint=label;
            y+=36;
        }
        d.popClipRect(); blocked=false;
    }
    private static <T> T next(List<T> options,T current) { return options.get((options.indexOf(current)+1)%options.size()); }
    private boolean setting(float x,float y,String key,String value) {
        text(x,y+8,sub,ui(key)); return button(x+177,y,175,31,value,false,true);
    }
    private void settings(float x,float y,float width) {
        boolean clicked=click;
        if (setting(x,y,"Theme",ui(prefs.themePreset))) prefs.themePreset=next(ClientPrefs.THEMES,prefs.themePreset);
        if (setting(x,y+38,"Scale",round(100*scale())+"%")) { prefs.uiScale=next(ClientPrefs.SCALES,scale()); fit=true; }
        if (setting(x,y+76,"Labels",ui(prefs.showLabelsMode))) prefs.showLabelsMode=next(ClientPrefs.LABELS,prefs.showLabelsMode);
        if (setting(x,y+114,"Edges",ui(prefs.edgeStyle))) prefs.edgeStyle=next(ClientPrefs.EDGES,prefs.edgeStyle);
        if (setting(x,y+152,"Motion",ui(reduced?"On":"Off"))) prefs.reducedMotion=!reduced;
        if (setting(x,y+190,"Language",russian?"RU":"EN")) russian=!russian;
        if (setting(x,y+228,"PinnedHud",ui(prefs.pinnedHudVisible?"On":"Off"))) prefs.pinnedHudVisible=!prefs.pinnedHudVisible;
        if (clicked && !click) savePrefs();
        y+=272;
        if (button(x,y,153,32,ui("Reload")+"  Ctrl+R",false,true)) KnoxQuestOverlay.reloadData();
        if (button(x+161,y,width-161,32,ui("MoveHUD"),false,prefs.pinnedHudVisible && !s.pinnedQuestIds().isEmpty())) {
            sheet=Panel.NONE; editHud=true;
        }
        if (!book.emergency().isEmpty()) {
            y+=41;
            if (button(x,y,width,32,ui("Emergency"),false,true)) sheet=Panel.EMERGENCY;
        }
        d.addText(font,14,x,y+46,muted,ui("FontRestart"),width);
    }
    private void guide(float x,float y,float width) {
        int i=0;
        for (var state:QuestState.values()) {
            float v=y+17+33*i++;
            d.addCircleFilled(x+14,v,10,card); d.addCircle(x+14,v,10,stateColor(state),24,2.5f);
            text(x+37,v-8,sub,ui(state.name()));
        }
        d.addText(font,16,x+226,y+6,ink,ui("Help"),width-230);
        d.addLine(x,y+178,x+width,y+178,line);
        y+=197;
        for(String key:List.of("GuideTasks","GuideRewards","GuideTeams")) {
            small(x,y,brass,ui(key)); d.addText(font,16,x+134,y,sub,ui(key+"Text"),width-134); y+=55;
        }
        if (!store.active() || store.previewOnly()) small(x,y,muted,ui("Preview"));
    }

    void loadPrefs(Path file) {
        prefsFile=file;
        var b=store.getSnapshot().book();
        prefs.lang=russian?"RU":"EN"; prefs.reducedMotion=b.theme().reducedMotionDefault(); prefs.edgeStyle=b.theme().edgeStyle();
        for (var g:b.groups()) if (g.defaultCollapsed()) prefs.collapsedGroups.add(g.id());
        prefs=ClientPrefs.load(file,prefs); russian=prefs.lang.equals("RU");
        railWidth=prefs.sidebarPinned?RAIL:TAB;
    }
    private void savePrefs() {
        prefs.lang=russian?"RU":"EN";
        try { if (prefsFile!=null) prefs.save(prefsFile); }
        catch (IOException | RuntimeException ex) { System.err.println("[KnoxQuest] Cannot save client settings: "+ex); }
    }
    boolean hasOverlay(RenderSnapshot snap) {
        if (snap==null) return false;
        if (prefs.pinnedHudVisible && !snap.pinnedQuestIds().isEmpty()) return true;
        return !snap.toasts().isEmpty() && System.nanoTime()-snap.toasts().getLast().started()<3_600_000_000L;
    }
    void overlay(RenderSnapshot snap, boolean interactive) {
        if (!hasOverlay(snap)) return;
        if (s!=snap) update(snap);
        d=ImGui.getForegroundDrawList(); font=ImGui.getFont();
        w=ImGui.getIO().getDisplaySizeX(); h=ImGui.getIO().getDisplaySizeY();
        if (!interactive) { editHud=moving=false; }
        if (prefs.pinnedHudVisible && !s.pinnedQuestIds().isEmpty() && (!interactive || editHud)) pinnedHud(interactive);
        if (interactive && (searching || sheet!=Panel.NONE || editHud || selected!=null)) return;
        long now=System.nanoTime(); float y=interactive ? TOP+10 : 24;
        for (var t:s.toasts()) {
            float age=(now-t.started())/1e9f;
            if (age>=3.6f) continue;
            var q=book.quests().get(t.questId());
            if (q==null) continue;
            float fade=reduced ? 1:clamp(min(age/.18f,(3.6f-age)/.4f),0,1);
            int a=round(255*fade); float x=w/2-172, top=y-(1-fade)*20;
            boolean ready=t.ready() && s.state(q.id())==COMPLETE_UNCLAIMED;
            int tint=withAlpha(ready ? gold():green,a);
            box(x,top,344,56,withAlpha(panel,a),withAlpha(rim,a),8);
            d.addRectFilled(x+1,top+7,x+4,top+49,tint,2);
            icon(q.icon(),x+29,top+28,31,a); small(x+55,top+9,tint,ui(ready?"COMPLETE_UNCLAIMED":"Completed"));
            text(x+55,top+28,withAlpha(ink,a),shorten(tr(q.titleKey()),275)); y+=63;
        }
    }
    private void pinnedHud(boolean editing) {
        int rows=min(s.pinnedQuestIds().size(),max(1,(int)((h-112)/42)));
        float width=276,height=36+rows*42, maxX=max(1,w-width-16),maxY=max(1,h-height-TOP-16);
        float x=8+prefs.x*maxX,y=TOP+8+prefs.y*maxY;
        if (editing) {
            d.addRectFilled(0,TOP,w,h,withAlpha(bg,170));
            if (pressed(hit(x,y,width,height))) { moving=true; dragX=mx-x; dragY=my-y; }
            if (moving) {
                x=clamp(mx-dragX,8,maxX+8); y=clamp(my-dragY,TOP+8,maxY+TOP+8);
                if (!ImGui.isMouseDown(0)) {
                    prefs.x=(x-8)/maxX; prefs.y=(y-TOP-8)/maxY; savePrefs(); moving=editHud=false;
                }
            } else if (pressed(my>=TOP)) editHud=false;
        }
        box(x,y,width,height,withAlpha(panel,243),editing ? brass:rim,8);
        small(x+14,y+10,brass,ui(editing?"MoveHUD":"Pinned")+"   /   "+s.pinnedQuestIds().size());
        for (int i=0;i<rows;i++) {
            var q=book.quests().get(s.pinnedQuestIds().get(i));
            float top=y+32+i*42;
            icon(q.icon(),x+26,top+17,24,255);
            text(x+49,top+3,ink,shorten(tr(q.titleKey()),161));
            int tint=stateColor(s.state(q.id())); float fraction=s.fraction(q);
            small(x+221,top+4,tint,round(fraction*100)+"%"); progress(x+49,top+26,211,fraction,tint);
        }
    }
    private void tooltip(String value) {
        float wrap=min(278,w-40), width=min(wrap,1+(float)ceil(font.calcTextSizeAX(15,Float.MAX_VALUE,wrap,value)))+24;
        float height=min(h-16,font.calcTextSizeAY(15,Float.MAX_VALUE,wrap,value)+22);
        float x=clamp(mx+width+26>w?mx-width-18:mx+18,8,w-width-8), y=clamp(my+height+26>h?my-height-18:my+18,8,h-height-8);
        for (int i=3;i>0;i--) d.addRectFilled(x-2*i,y-i,x+width+2*i,y+height+3*i,withAlpha(0,39),8);
        box(x,y,width,height,card,rim,7);
        d.pushClipRect(x,y,x+width,y+height-5,true); d.addText(font,15,x+12,y+10,ink,value,wrap); d.popClipRect();
    }

    private float sx(float x) { return camera.worldToScreenX(x,cx); }
    private float sy(float y) { return camera.worldToScreenY(y,cy); }
    private float radius(Node n) { return theme.baseNodeSizePx()*.5f*n.quest().scale()*camera.getZoom(); }
    private void center(float x,float y,float zoom) {
        float scale=GraphCamera.WORLD_UNIT_PX*zoom;
        goal=new Camera(-x*scale,-y*scale,zoom);
    }
    private boolean shown(Node n) {
        if (!s.visible().contains(n.quest().id())) return false;
        if (n.link()) for (var z:chapter.zones()) if (!s.shown(z) && z.contains(n)) return false;
        return true;
    }
    private void frameChapter() {
        goal=GraphCamera.fit(chapter.nodes().stream().filter(this::shown).toList(),
                chapter.zones().stream().filter(s::shown).toList(),right-left,h-TOP);
        fit=false;
    }
    private void graph() {
        float pillX=right-223, pillY=h-59;
        boolean over=hit(left,TOP,right-left,h-TOP) && !hit(pillX,pillY,207,43);
        if (fit) { frameChapter(); camera.approach(goal,1); goal=null; }
        if (jump!=null) {
            for (var n : chapter.nodes()) if (n.quest().id().equals(jump)) center(n.x(),n.y(),1.05f);
            jump=null;
        }
        if (goal!=null) {
            camera.approach(goal,ease);
            if (abs(camera.getPanX()-goal.panX())+abs(camera.getPanY()-goal.panY())<.2f && abs(goal.zoom()-camera.getZoom())<.001f) {
                camera.approach(goal,1); goal=null;
            }
        }
        if (over && wheel!=0) { goal=null; camera.zoomAtCursor(wheel,mx,my,cx,cy); }
        hovered=null;
        if (over && !dragging) for (var n : chapter.nodes()) {
            float dx=sx(n.x())-mx, dy=sy(n.y())-my, r=radius(n)+4;
            if (dx*dx+dy*dy <= r*r && shown(n)) hovered=n;
        }
        if (over && hovered==null && ImGui.isMouseDoubleClicked(0)) { fit=true; selected=null; click=false; }
        String targetId=null;
        if (pressed(over)) {
            if (hovered!=null) targetId=hovered.quest().id();
            else { selected=null; dragging=true; }
        }
        if (over && ImGui.isMouseClicked(2)) dragging=true;
        if (blocked && !ImGui.isMouseDown(0) && !ImGui.isMouseDown(2)) dragging=false;
        if (dragging && selected==null && !searching && sheet==Panel.NONE) {
            dragging=ImGui.isMouseDown(0) || ImGui.isMouseDown(2);
            if (dragging) { goal=null; camera.panByScreenDelta(ImGui.getIO().getMouseDeltaX(),ImGui.getIO().getMouseDeltaY()); }
        }
        store.remember(chapter.id(),camera.position());
        String target=hovered==null ? selected : hovered.quest().id();
        if (!Objects.equals(target,focus)) {
            focus=target; bump=0;
            if (focus!=null) chain=book.chain(focus);
        }
        dim+=((focus==null ? 0 : 1)-dim)*ease; bump+=(1-bump)*ease;
        d.pushClipRect(left,TOP,right,h,true);
        grid();
        for (var z : chapter.zones()) {
            if (!s.shown(z)) continue;
            float pad=min(16,10*camera.getZoom());
            float x=sx(z.x())-pad,y=sy(z.y())-16,end=sx(z.x()+z.w())+pad,bottom=sy(z.y()+z.h())+16;
            if (end<left || x>right || bottom<TOP || y>h) continue;
            box(x,y,end-x,bottom-y,withAlpha(z.tint(),10),withAlpha(z.tint(),96),10);
            d.addLine(x+12,y,x+42,y,z.tint(),2);
            if (camera.getZoom()>.48f) small(x+14,y+11,z.tint(),shorten(tr(z.labelKey()).toUpperCase(Locale.ROOT),end-x-25));
        }
        for (var e : chapter.edges()) edge(e);
        drawn=0;
        for (var n : chapter.nodes()) {
            float x=sx(n.x()),y=sy(n.y()),r=radius(n);
            if (!GraphCamera.isNodeVisible(x,y,r+86,left,TOP,right,h) || !shown(n)) continue;
            drawNode(n,x,y,drawRadius(n),n==hovered); drawn++;
        }
        fade=reduced?0:max(0,fade-dt/.12f);
        if (fade>0) d.addRectFilled(left,TOP,right,h,withAlpha(bg,round(fade*205)));
        box(pillX,pillY,207,43,panel,rim,12);
        if (button(pillX+6,pillY+5,33,33,"-",false,camera.getZoom()>GraphCamera.MIN_ZOOM)) zoom(-1);
        text(pillX+47,pillY+13,ink,round(camera.getZoom()*100)+"%");
        if (button(pillX+96,pillY+5,33,33,"+",false,camera.getZoom()<GraphCamera.MAX_ZOOM)) zoom(1);
        if (button(pillX+135,pillY+5,66,33,ui("Fit"),false,true)) fit=true;
        if (targetId!=null) select(targetId);
        if (hovered!=null && !hovered.quest().id().equals(selected) && !ImGui.isMouseDown(0)) nodeTip(hovered);
        d.popClipRect();
    }
    private void zoom(float step) { goal=null; camera.zoomAtCursor(step,cx,cy,cx,cy); }
    private void grid() {
        float range=(float)hypot(right-left,h-TOP)/2;
        for (int i=12;i>0;i--) d.addCircleFilled(cx,cy,range*i/12,withAlpha(color("canvas_center"),46),44);
        if (chapter.bgTint()!=0) d.addRectFilled(left,TOP,right,h,withAlpha(chapter.bgTint(),15));
        float step=GraphCamera.WORLD_UNIT_PX*camera.getZoom()/2;
        while (step<14) step*=4;
        int minor=withAlpha(color("canvas_grid"),(int)(63*clamp((camera.getZoom()-.3f)*2,0,1)));
        int major=withAlpha(color("canvas_grid"),104);
        for (int axis=0;axis<2;axis++) {
            float origin=axis==0 ? sx(0):sy(0), start=axis==0 ? left:TOP, end=axis==0 ? right:h;
            float first=start+((origin-start)%(step*4)+step*4)%(step*4)-step*4;
            for (int i=0;i<=(end-first)/step;i++) {
                float p=round(first+i*step); int col=i%4==0 ? major : minor;
                if (axis==0) { d.addLine(p,TOP,p,h,col); d.addLine(p,TOP,p,TOP+8,withAlpha(sub,col>>>24)); }
                else { d.addLine(left,p,right,p,col); d.addLine(left,p,left+8,p,withAlpha(sub,col>>>24)); }
            }
        }
    }
    private float drawRadius(Node n) {
        float r=radius(n);
        return n==hovered && !GraphCamera.compact(r) ? r*(1+(theme.hoverScale()-1)*bump):r;
    }
    private float extent(Node n,float dx,float dy) {
        float r=drawRadius(n);
        if (GraphCamera.compact(r)) return max(1.5f,r);
        var q=n.quest();
        if (!q.shape().equals("none") && (n==hovered || q.id().equals(selected) || !q.tier().equals("standard"))) r+=5;
        return NodeShape.rim(q.shape(),dx,dy)*r+theme.borderThicknessPx()*.5f;
    }
    private void edge(Edge edge) {
        Node a=edge.from(), b=edge.to();
        float x=sx(a.x()),y=sy(a.y()),u=sx(b.x()),v=sy(b.y());
        if (max(x,u)<left-12 || min(x,u)>right+12 || max(y,v)<TOP-12 || min(y,v)>h+12) return;
        String from=a.quest().id(), to=b.quest().id();
        if (!shown(a) || !shown(b)) return;
        float dx=u-x,dy=v-y,len=(float)hypot(dx,dy);
        float detail=clamp(camera.getZoom()*2,.15f,1);
        if (len < radius(a)+radius(b)+8*detail) return;
        boolean hot=focus!=null && chain.contains(from) && chain.contains(to);
        int col=s.state(from).done() ? color("edge_completed") : s.state(to)==LOCKED ? color("edge_locked") : color("edge_unlocked");
        col=hot ? (s.state(from).done()?green:brass) : withAlpha(col,(int)(224-165*dim));
        float thick=max(1,theme.edgeThicknessPx()*detail)+(hot ? 1:0);
        boolean straight=prefs.edgeStyle.equals("straight") || abs(dx)<radius(a)+radius(b)+25;
        float ax=straight ? dx/len : signum(dx), ay=straight ? dy/len : 0;
        float start=extent(a,ax,ay),end=extent(b,-ax,-ay);
        if (len<=start+end) return;
        x+=ax*start; y+=ay*start; u-=ax*end; v-=ay*end;
        float mid=(x+u)/2;
        if (straight) d.addLine(x,y,u,v,col,thick);
        else if (prefs.edgeStyle.equals("orthogonal")) {
            d.addLine(x,y,mid,y,col,thick); d.addLine(mid,y,mid,v,col,thick); d.addLine(mid,v,u,v,col,thick);
        } else d.addBezierCubic(x,y,mid,y,mid,v,u,v,col,thick,20);
        ax*=detail; ay*=detail;
        float bx=u-ax*9,by=v-ay*9;
        d.addTriangleFilled(u,v,bx-ay*5,by+ax*5,bx+ay*5,by-ax*5,col);
    }
    private void drawNode(Node n,float x,float y,float r,boolean hover) {
        Quest q=n.quest(); String id=q.id(); QuestState state=s.state(id);
        boolean active=id.equals(selected) || hover, large=!q.tier().equals("standard");
        int alpha=matches.contains(id) ? chain.contains(id) ? 255 : (int)(255-162*dim) : 58;
        if (active) alpha=255;
        int tint=withAlpha(stateColor(state),alpha);
        if (GraphCamera.compact(r)) {
            d.addCircleFilled(x,y,max(1.5f,r),active ? brass:tint,10);
            return;
        }
        d.addCircleFilled(x+1,y+5,r+5,withAlpha(0,alpha/3),28);
        if (state==COMPLETE_UNCLAIMED || active) {
            for (int i=1;i<=3;i++) d.addCircleFilled(x,y,r+i*5,withAlpha(brass,(int)((.06f+.05f*pulse)*alpha)),32);
        }
        if (q.optional()) for (int i=0;i<18;i++) {
            d.pathArcTo(x,y,r+10,i*TAU/18,(i+.57f)*TAU/18,3); d.pathStroke(tint,0,1.6f);
        }
        if (large || active) shape(q.shape(),x,y,r+5,0,active ? brass : tint,1.4f);
        shape(q.shape(),x,y,r,withAlpha(card,alpha),tint,theme.borderThicknessPx());
        float pad=r*.72f, iy=q.shape().equals("heart")?y-2:y;
        if (q.shape().equals("none")) box(x-pad,iy-pad,pad*2,pad*2,withAlpha(bg,alpha),tint,pad*.28f);
        else d.addCircleFilled(x,iy,pad,withAlpha(bg,alpha),32);
        icon(q.icon(),x,iy,r*1.3f,state==LOCKED ? alpha*4/5 : alpha);
        if (state==IN_PROGRESS) {
            float end=TAU*s.fraction(q)-TAU/4;
            d.pathArcTo(x,y,r+6,-TAU/4,end,32); d.pathStroke(tint,0,3);
            d.addCircleFilled(x+(r+6)*(float)cos(end),y+(r+6)*(float)sin(end),2+pulse,tint);
        }
        float bx=x+r*.75f,by=y-r*.73f;
        if (state.done() || state==LOCKED && !q.hideLockIcon()) {
            d.addCircleFilled(bx,by,10,tint,20);
            if (state==CLAIMED) {
                d.addLine(bx-5,by,bx-1,by+4,bg,2); d.addLine(bx-1,by+4,bx+5,by-4,bg,2);
            } else if (state==LOCKED) {
                d.addCircle(bx,by-2,3,bg,14,1.7f); d.addRectFilled(bx-5,by-1,bx+5,by+5,bg,1);
            } else { d.addLine(bx,by-5,bx,by+1,bg,2); d.addCircleFilled(bx,by+5,1.5f,bg); }
        }
        if (n.link()) {
            float lx=x-r*.74f;
            d.addCircleFilled(lx,by,11,panel);
            d.addRect(lx-7,by-1,lx+1,by+5,brass,3); d.addRect(lx-1,by-5,lx+7,by+1,brass,3);
        }
        float fade=active || prefs.showLabelsMode.equals("always") ? 1 : prefs.showLabelsMode.equals("hover") ? 0:clamp((camera.getZoom()-.42f)*3.2f,0,1);
        if (fade>0) {
            float limit=clamp(182*camera.getZoom(),92,194), size=theme.labelSizePx();
            String title=tr(q.titleKey()),second="";
            if (width(title)>limit) {
                int split=title.lastIndexOf(' ',shorten(title,limit).length());
                if (split>0) { second=shorten(title.substring(split+1),limit); title=title.substring(0,split); }
                else title=shorten(title,limit);
            }
            float half=max(width(title),width(second))*size/ImGui.getFontSize()/2;
            float top=y+max(q.shape().equals("gear")?r+(active||large?5:0):extent(n,0,1),q.optional()?r+10:state==IN_PROGRESS?r+6:0)+7;
            int opacity=(int)(fade*alpha);
            d.addRectFilled(x-half-8,top,x+half+8,top+size*(second.isEmpty()?1:2)+8,withAlpha(0x00110e0b,opacity*4/5),7);
            int label=withAlpha(active ? brass : state==LOCKED ? sub : ink,opacity);
            small(x-width(title)*size/ImGui.getFontSize()/2,top+4,label,title);
            if (!second.isEmpty()) small(x-width(second)*size/ImGui.getFontSize()/2,top+4+size,label,second);
        }
    }
    private void shape(String shape,float x,float y,float r,int fill,int stroke,float thickness) {
        if (shape.equals("none")) return;
        if (shape.equals("circle")) {
            d.addCircleFilled(x,y,r,fill,40); d.addCircle(x,y,r,stroke,40,thickness); return;
        }
        if (shape.equals("square") || shape.equals("rsquare")) {
            float corner=shape.equals("square") ? 0:r*.28f;
            d.addRectFilled(x-r,y-r,x+r,y+r,fill,corner); d.addRect(x-r,y-r,x+r,y+r,stroke,corner,0,thickness); return;
        }
        var path=NodeShape.path(shape);
        if (!shape.equals("gear") && !shape.equals("heart") && fill!=0) {
            for (var p:path) d.pathLineTo(x+r*p.x(),y+r*p.y());
            d.pathFillConvex(fill);
        }
        for (var p:path) d.pathLineTo(x+r*p.x(),y+r*p.y());
        d.pathStroke(stroke,ImDrawFlags.Closed,thickness);
    }
    private void nodeTip(Node n) {
        var q=n.quest();
        int done=0;
        for (var t:q.tasks()) if (s.value(q,t)>=t.target()) done++;
        hint=tr(q.titleKey())+"\n"+ui(s.state(q.id()).name())+"   /   "+ui(q.tier())+"\n"+ui("Tasks")+"  "+done+"/"+q.tasks().size()
                +"     "+ui("Rewards")+"  "+s.rewards(q).size()+(q.optional()?"   /   "+ui("OPTIONAL"):"")+(n.link()?"   /   "+ui("Link"):"");
    }
    private void chip(float x,float y,QuestState state) {
        String title=ui(state.name()); int color=stateColor(state);
        box(x,y,width(title)+14,21,withAlpha(color,30),withAlpha(color,120),9);
        small(x+8,y+3,state==LOCKED ? sub : color,title);
    }

    private void modal(Quest q) {
        float width=modalWidth(),x=(w-width)/2,height=modalHeight(q),y=(h+TOP-height)/2;
        var state=s.state(q.id());
        boolean backdrop=!blocked && my>=TOP && !overQuest();
        d.addRectFilled(0,TOP,w,h,withAlpha(0x00090605,153));
        if (pressed(backdrop)) { visit(chapter,null); return; }
        surface(x,y,width,height);
        int tint=stateColor(state);
        d.addRectFilled(x+1,y+1,x+width-1,y+85,card,9,ImDrawFlags.RoundCornersTop);
        d.addLine(x,y+85,x+width,y+85,line);
        shape(q.shape(),x+46,y+42,30,bg,tint,2);
        d.addCircleFilled(x+46,y+42,21,bg,28); icon(q.icon(),x+46,y+(q.shape().equals("heart")?40:42),38,255);
        float end=x+width-16;
        if (button(end-31,y+16,31,31,"×",false,true)) { visit(chapter,null); return; }
        end-=39;
        boolean pinned=s.pinnedQuestIds().contains(q.id());
        if (button(end-88,y+16,88,31,ui("Pin"),false,true)) intents.pin(q.id());
        if (pinned) {
            d.addRect(end-88,y+16,end,y+47,withAlpha(green,125),6);
            d.addLine(end-17,y+32,end-14,y+35,green,1.7f); d.addLine(end-14,y+35,end-8,y+28,green,1.7f);
            if (hit(end-88,y+16,88,31)) hint=ui("Unpin");
        }
        end-=96;
        for (var t:q.tasks()) if ((t.type()==TaskType.VISIT || t.type()==TaskType.DRIVE)
                && t.params().get("x") instanceof Number tx && t.params().get("y") instanceof Number ty) {
            if (button(end-74,y+16,74,31,ui("Map"),false,store.active())) store.map(tx.intValue(),ty.intValue());
            if (hit(end-74,y+16,74,31)) hint=ui("MapTip");
            end-=82;
            break;
        }
        if (dev) {
            if (button(end-83,y+16,83,31,"Copy ID",false,true)) ImGui.setClipboardText(q.id());
            end-=91;
        }
        heading(x+90,y+15,shorten(tr(q.titleKey()),(end-x-94)*ImGui.getFontSize()/theme.titleSizePx()));
        chip(x+90,y+47,state);
        float subtitle=x+116+width(ui(state.name()));
        int remaining=s.remaining("r:"+q.id(),System.nanoTime());
        String repeat="";
        if (remaining>0) repeat=ui("Cooldown")+"  "+countdown(remaining);
        else if (q.repeatable()) repeat=ui(q.schedule().equals("none")?"REPEATABLE":q.schedule())
                +(q.cooldownSeconds()>0?"  /  "+duration(q.cooldownSeconds()):"");
        if (!repeat.isEmpty()) text(x+width-20-width(repeat),y+51,brass,repeat);
        small(subtitle,y+51,sub,shorten(q.subtitleKey().isEmpty()?chapterTitle(q.chapterId()):tr(q.subtitleKey()),x+width-subtitle-width(repeat)-52));
        description(q,x+21,y+96,width-42);
        float a=x+20, taskWidth=round((width-66)*.545f), b=a+taskWidth+26, rewardWidth=x+width-20-b;
        float top=y+192, bottom=y+height-16;
        section(a,top-28,ui("Tasks"),taskWidth); section(b,top-28,ui("Rewards"),rewardWidth);
        d.addLine(b-13,top-27,b-13,bottom,line);
        boolean inside=hit(x,top,width,bottom-top),prior=blocked;
        if (inside) bodyScroll=clamp(bodyScroll-wheel*45,0,bodyLimit);
        blocked=!inside;
        d.pushClipRect(x,top,x+width,bottom,true);
        float row=top-bodyScroll;
        for (var t:q.tasks()) { task(q,t,a,row,taskWidth); row+=82; }
        if (dev) {
            small(a,row+2,muted,"ID: "+q.id()+"   /   Shape: "+q.shape());
            if (store.admin()) {
                float half=(taskWidth-6)/2;
                if (button(a,row+25,half,30,ui("DevComplete"),false,state!=LOCKED)) intents.preview(q.id());
                boolean confirm=ImGui.getTime()<confirmReset;
                if (button(a+half+6,row+25,half,30,ui(confirm?"ConfirmReset":"Reset"),false,s.profile().owner().isEmpty())) {
                    if (confirm) { store.reset(); confirmReset=0; } else confirmReset=ImGui.getTime()+3;
                }
            }
            row+=64;
        }
        float endY=rewards(q,b,top-bodyScroll,rewardWidth,bottom-bodyScroll);
        bodyLimit=max(0,max(row-6,endY)+bodyScroll-bottom);
        d.popClipRect(); blocked=prior;
        scrollbar(x+width-7,top,bottom-top,bodyScroll,bodyLimit);
        wings(q,x,y,width);
    }
    private float modalWidth() { return min(736,w-310); }
    private float modalHeight(Quest q) {
        int slots=0, rows=0;
        for (var r:s.rewards(q)) {
            if (r.type()==RewardType.CHOICE) {
                rows+=(slots+3)/4+1+(book.tables().get(r.tableId()).entries().size()+3)/4; slots=0;
            } else slots++;
        }
        float content=max(q.tasks().size()*82+(dev?64:0),max(186,(rows+(slots+3)/4)*62+55));
        return min(h-TOP-36,208+content);
    }
    private boolean overQuest() {
        float width=modalWidth(),x=(w-width)/2,height=modalHeight(book.quests().get(selected)),y=(h+TOP-height)/2;
        if (mx>=x && mx<x+width && my>=y && my<y+height) return true;
        float tab=min(174,x-10), side=mx<x?x-mx:mx-x-width;
        if (side<0 || side>min(225,x-8)) return false;
        if (wingIds(book.quests().get(selected),mx<x?-1:1).isEmpty()) return false;
        if (side<=tab && my>=y+58 && my<y+98) return true;
        return wing!=0 && (mx<x?-1:1)==wing && my>=y+104 && my<y+116+wingRows*52;
    }
    private List<String> wingIds(Quest q,int dir) {
        return (dir<0?q.dependencies():book.unlocks().getOrDefault(q.id(),List.of())).stream().filter(s.visible()::contains).toList();
    }
    private void wings(Quest q,float x,float y,float width) {
        float size=min(174,x-10);
        for (int dir=-1;dir<=1;dir+=2) {
            var ids=wingIds(q,dir);
            if (ids.isEmpty()) continue;
            float px=dir<0?x-size:x+width, py=y+58;
            String label=ui(dir<0?"Requires":"Unlocks")+" ("+ids.size()+")";
            boolean hover=hit(px,py,size,40);
            int tint=wing==dir?brass:ink;
            box(px,py,size,40,hover?line:card,wing==dir?brass:rim,7);
            glyph(dir<0?"Back":"Forward",px+(dir<0?17:size-17),py+20,tint);
            small(px+(dir<0?33:12),py+13,tint,shorten(label,(size-42)*ImGui.getFontSize()/theme.labelSizePx()));
            if (pressed(hover)) { wing=wing==dir?0:dir; wingOffset=0; }
            if (wing!=dir) continue;
            size=min(225,x-8); px=dir<0?x-size:x+width; py=y+104;
            wingRows=min(ids.size(),max(1,(int)((h-py-22)/52)));
            float height=12+wingRows*52;
            wingOffset=(int)clamp(wingOffset-(hit(px,py,size,height)?wheel:0),0,ids.size()-wingRows);
            surface(px,py,size,height);
            for (int i=0;i<wingRows;i++) {
                var target=book.quests().get(ids.get(wingOffset+i)); float top=py+6+i*52;
                boolean hot=hit(px+5,top,size-10,50);
                if (hot) d.addRectFilled(px+5,top,px+size-5,top+50,card,5);
                icon(target.icon(),px+23,top+24,24,255);
                text(px+43,top+5,ink,shorten(tr(target.titleKey()),size-53));
                String chapter=shorten(chapterTitle(target.chapterId()),size-60);
                box(px+42,top+25,width(chapter)+10,19,card,line,5); small(px+47,top+27,blue,chapter);
                if (hot) hint=tr(target.titleKey())+"\n"+chapterTitle(target.chapterId());
                if (pressed(hot)) { select(target.id()); return; }
            }
            scrollbar(px+size-5,py+6,height-12,wingOffset*52,(ids.size()-wingRows)*52);
            size=min(174,x-10);
        }
    }
    private String countdown(int seconds) {
        return String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
    }
    private String duration(int seconds) {
        int unit=seconds%3600==0?3600:seconds%60==0?60:1;
        return seconds/unit+" "+ui(unit==3600?"Hours":unit==60?"Minutes":"Seconds");
    }
    private void description(Quest q,float x,float y,float width) {
        String desc=tr(q.descKey());
        if (!desc.equals(richText)) { richText=desc; spans=Markup.parse(desc); descScroll=0; }
        boolean inside=hit(x,y,width,58);
        if (inside) descScroll=clamp(descScroll-wheel*20,0,descLimit);
        d.pushClipRect(x,y,x+width,y+58,true);
        float px=x, py=y-descScroll;
        for (var span:spans) {
            if (span.text().equals("\n")) { px=x; py+=20; continue; }
            boolean link=span.quest()!=null && s.visible().contains(span.quest());
            int col=link?blue:span.color()!=0?span.color():span.bold()?ink:sub;
            String value=span.text();
            for (int i=0;i<value.length();) {
                int j=value.indexOf(' ',i);
                if (j==i) { if (px>x) px+=width(" "); i++; continue; }
                if (j<0) j=value.length();
                String word=value.substring(i,j);
                if (px>x && px+width(word)>x+width-8) { px=x; py+=20; }
                if (width(word)>width-8) {
                    int end=value.offsetByCodePoints(i,1);
                    while (end<j && width(value.substring(i,end))<width-24) end=value.offsetByCodePoints(end,1);
                    j=end; word=value.substring(i,j);
                }
                float len=width(word);
                text(px,py,col,word);
                if (span.bold()) text(px+1,py,withAlpha(col,160),word);
                if (link) {
                    boolean hover=inside && hit(px,py,len+3,18);
                    d.addLine(px,py+17,px+len,py+17,hover?ink:blue,hover?2:1);
                    if (pressed(hover)) { d.popClipRect(); select(span.quest()); return; }
                }
                px+=len; i=j;
            }
        }
        d.popClipRect(); descLimit=max(0,py+descScroll+18-y-58);
        scrollbar(x+width-2,y,58,descScroll,descLimit);
    }
    private void section(float x,float y,String title,float width) {
        text(x,y,ink,title); d.addLine(x+width(title)+12,y+8,x+width,y+8,rim);
    }
    private void task(Quest q,TaskSpec t,float x,float y,float width) {
        var state=s.state(q.id()); int cur=s.value(q,t); boolean done=cur>=t.target();
        boolean check=t.type()==TaskType.CHECKMARK;
        box(x,y,width,74,card,line,7); box(x+10,y+10,38,38,bg,rim,6);
        icon(t.icon().isEmpty()?q.icon():t.icon(),x+29,y+29,29,255);
        String label=t.labelKey().isEmpty()?ui(t.type().name()):tr(t.labelKey());
        text(x+58,y+9,ink,shorten(label,width-160));
        small(x+58,y+32,done?green:sub,ui(t.optional()?"OPTIONAL":t.consume()?"Consume":"Detect"));
        if (!t.bonusRewards().isEmpty()) {
            var bonus=t.bonusRewards().getFirst(); String badge=bonus.type()==RewardType.XP?"+"+bonus.count()+" XP":"+"+t.bonusRewards().size()+" "+ui("Bonus");
            float start=x+width-111-width(badge);
            box(start,y+29,width(badge)+12,20,bg,gold(),5); small(start+6,y+32,gold(),badge);
            if (hit(start,y+29,width(badge)+12,20)) hint=String.join("\n",t.bonusRewards().stream().map(this::itemName).toList());
        }
        float bx=x+width-94;
        boolean manual=switch(t.type()) {
            case CHECKMARK, ITEM, FLUID -> true;
            case SKILL, STAGE, SURVIVE, VISIT -> q.repeatable();
            default -> false;
        };
        boolean enabled=store.active() && state!=LOCKED && (store.previewOnly()?check && state!=CLAIMED:manual && !done);
        if (button(bx,y+11,84,31,ui(store.previewOnly()&&check&&done?"Undo":t.consume()?"Submit":"Check"),enabled,enabled))
            intents.toggleCheck(q.id(),t.id());
        if (!manual && hit(bx,y+11,84,31)) hint=ui("TrackerTip");
        if (hit(x+56,y+5,width-155,23) && width(label)>width-160) hint=label;
        if (t.consume() && !done) cur=s.progress().getOrDefault("h:"+q.id()+":"+t.id(),cur);
        String number=cur+" / "+t.target();
        progress(x+12,y+57,width-width(number)-34,(float)cur/t.target(),done?green:blue);
        small(x+width-10-width(number)*.9f,y+52,ink,number);
    }
    private float rewards(Quest q,float x,float y,float width,float bottom) {
        var state=s.state(q.id()); boolean eligible=store.active() && state==COMPLETE_UNCLAIMED;
        int cols=max(1,(int)((width+10)/62)),slot=0;
        for (var r:s.rewards(q)) {
            if (r.type()==RewardType.CHOICE) {
                if (slot>0) { y+=64; slot=0; }
                var options=book.tables().get(r.tableId()).entries(); int chosen=s.choice(q,r);
                eligible &= chosen>=0 || s.claimed(q,r);
                small(x,y+2,gold(),ui("CHOICE")+"   /   1 "+ui("Of")+" "+options.size());
                if (chosen>=0) small(x+width-width(ui("Selected")),y+2,green,ui("Selected"));
                y+=30;
                for (int i=0;i<options.size();i++) {
                    float px=x+slot*62;
                    tile(px,y,q,options.get(i),chosen==i,true);
                    if (r.teamReward() && hit(px,y,52,52)) hint+="\n"+ui("TeamReward");
                    if (state==COMPLETE_UNCLAIMED && !s.claimed(q,r) && pressed(hit(px,y,52,52))) intents.choose(q.id(),r.id(),i);
                    if (++slot==cols) { slot=0; y+=64; }
                }
                if (slot>0) { slot=0; y+=64; }
            } else {
                tile(x+slot*62,y,q,r,false,false);
                if (r.teamReward() && hit(x+slot*62,y,52,52)) hint+="\n"+ui("TeamReward");
                if (++slot==cols) { slot=0; y+=64; }
            }
        }
        if (slot>0) y+=64;
        y=max(y+6,bottom-41);
        if (button(x,y,width,40,ui(state==CLAIMED?"CLAIMED":"Claim"),true,eligible)) intents.claim(q.id());
        return y+41;
    }

    private String itemName(RewardSpec r) {
        if (!r.labelKey().isEmpty()) return tr(r.labelKey());
        if (r.type()==RewardType.XP) return r.params().get("perk")+"  +"+r.count()+" XP";
        if (r.type()==RewardType.ITEM) return textures.name((String)r.params().get("item"))+"  ×"+r.count();
        return ui(r.type().name());
    }
    private void tile(float x,float y,Quest q,RewardSpec r,boolean selected,boolean option) {
        boolean hover=hit(x,y,52,52);
        int tint=switch(r.type()) {
            case ITEM -> blue; case XP -> green; case RECIPE,TRAIT,TITLE,STAGE -> 0xffffbca9; default -> gold();
        };
        if (selected) d.addRect(x-3,y-3,x+55,y+55,gold(),8,0,2.4f);
        box(x,y,52,52,hover && option?line:bg,hover?ink:selected?gold():rim,6);
        icon(r.icon().isEmpty()?q.icon():r.icon(),x+26,y+22,36,255);
        d.addRectFilled(x+4,y+49,x+48,y+52,selected?gold():tint,2);
        String badge=switch(r.type()) {
            case ITEM -> "×"+r.count(); case XP -> "+"+r.count()+" XP";
            case TITLE,RECIPE,TRAIT,STAGE -> r.type().name(); case MAP_REVEAL -> ui("Map");
            default -> "×"+book.tables().get(r.tableId()).rolls();
        };
        float size=min(13,44*ImGui.getFontSize()/width(badge)),start=x+48-width(badge)*size/ImGui.getFontSize();
        d.addRectFilled(start-3,y+33,x+51,y+49,withAlpha(bg,238),3); d.addText(font,size,round(start),y+34,ink,badge);
        if (selected) {
            d.addCircleFilled(x+47,y+4,9,gold(),20);
            d.addLine(x+43,y+4,x+46,y+7,bg,2); d.addLine(x+46,y+7,x+51,y+1,bg,2);
        }
        if (hover) {
            hint=itemName(r);
            if (!r.tableId().isEmpty()) {
                var table=book.tables().get(r.tableId());
                double weight=table.entries().stream().mapToDouble(RewardSpec::weight).sum();
                var details=new StringBuilder(tr(table.titleKey()));
                for (var entry:table.entries()) details.append('\n').append(itemName(entry)).append(r.type()==RewardType.ALL_TABLE ? "" :
                        "    "+round(100*entry.weight()/weight)+"%");
                hint=details.toString();
            }
        }
    }

}
