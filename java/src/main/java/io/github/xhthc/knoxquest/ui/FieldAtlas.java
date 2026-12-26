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
    private static final float TOP=52, FOOT=52, RAIL=254, TAB=18, TAU=(float)(PI*2);
    private enum Panel { NONE, FILTER, SETTINGS, GUIDE, EMERGENCY, TEAMS }
    private Panel sheet=Panel.NONE;
    private final SnapshotStore store;
    private final ProgressStore intents;
    private final ItemTextureCache textures;
    private final GraphCamera camera = new GraphCamera();
    private Navigation navigation=new Navigation();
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
    private int beforeOffset, afterOffset, emergencyOffset;
    private float railWidth=RAIL, fade, descScroll, descLimit, bodyScroll, bodyLimit;
    private double pinFeedback,confirmReset;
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
    private float w,h,left,right,cx,cy,mx,my,dt,ease,pixel;
    private int bg,panel,card,well,line,rim,ink,sub,muted,brass,green;
    private ImDrawList d;
    Map<String,KnoxQuestOverlay.Faces> fonts=Map.of();
    private ImFont font,bold,display,label;

    KnoxQuestOverlay.Faces faces() { return fonts.get(prefs.themePreset); }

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
        selected=jump=id; beforeOffset=afterOffset=0; bodyScroll=bodyLimit=descScroll=descLimit=0;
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
        var faces=faces();
        if (faces==null) {
            font=bold=display=label=ImGui.getFont(); russian=false;
        } else {
            font=faces.body(); bold=faces.bold(); display=faces.heading(); label=faces.label();
        }
        pixel=1/ImGui.getIO().getDisplayFramebufferScaleX();
        if (palette!=theme.presets().get(prefs.themePreset)) {
            palette=theme.presets().get(prefs.themePreset);
            bg = color("canvas_bg"); panel = color("panel_bg"); card = color("panel_elevated");
            line = color("border_subtle"); rim = color("border_strong"); ink = color("text_primary");
            sub = color("text_secondary"); muted = color("text_muted"); brass = color("accent_primary");
            green = color("state_completed"); well=color("slot_bg");
        }
        if (selected!=null && (!s.visible().contains(selected) || chapter==null || !book.quests().get(selected).chapterId().equals(chapter.id()))) selected=jump=null;
        if (sheet==Panel.EMERGENCY && book.emergency().isEmpty()) sheet=Panel.NONE;
        if (sheet==Panel.TEAMS && (!store.active() || s.profile().user().isEmpty())) sheet=Panel.NONE;
        if (chapter == null || !shown(chapter)) {
            switchTo(book.chapters().stream().filter(this::shown).findFirst().orElse(null));
            if (chapter!=null) navigation.visit(chapter.id(),null);
        }
    }

    void draw(RenderSnapshot snap, float wheel, boolean dev, float ms, int before, int after) {
        update(snap);
        var io = ImGui.getIO();
        w = io.getDisplaySizeX(); h = io.getDisplaySizeY(); dt = min(.08f,io.getDeltaTime());
        this.dev = dev; this.wheel = wheel;
        textInput=io.getWantTextInput();
        mx=queued?pressX:ImGui.getMousePosX(); my=queued?pressY:ImGui.getMousePosY(); click=queued; queued=false;
        ease = reduced ? 1 : 1-(float)exp(-dt*17);
        left=rail?RAIL:0; right=w; cx=(left+w)/2; cy=(TOP+h-FOOT)/2;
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
            d = ImGui.getWindowDrawList();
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
            else text(left+30,TOP+30,sub,ui("Empty"));
            if (fonts.isEmpty()) {
                d.addRectFilled(left,TOP,right,TOP+25,panel);
                small(max(left,TAB)+16,TOP+6,brass,ui("MissingFont"));
            }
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
                box(left+8,h-FOOT-43, min(520,right-left-16),34,panel,rim);
                text(left+16,h-FOOT-35,brass,"[DEV] " + (faces()==null?"ASCII":faces().name()) + "   FBO " + before+"/"+after+"   " + round(ms*100)/100f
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
            case LOCKED -> color("state_locked"); case AVAILABLE -> color("state_available"); case IN_PROGRESS -> color("state_in_progress");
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
    private float width(ImFont face,String value) { return face.calcTextSizeAX(face.getFontSize(),Float.MAX_VALUE,0,value); }
    private float width(String value) { return width(font,value); }
    private String shorten(String text,float max) { return shorten(font,text,max); }
    private String shorten(ImFont face,String text,float max) {
        if (width(face,text) <= max) return text;
        String suffix=fonts.isEmpty()?"...":"…";
        max-=width(face,suffix);
        if (max<0) return "";
        int end = text.length();
        while (end > 0 && width(face,text.substring(0,end)) > max) end = text.offsetByCodePoints(end,-1);
        return text.substring(0,end)+suffix;
    }
    private void write(ImFont face,float x,float y,int col,String value) { d.addText(face,face.getFontSize(),round(x),round(y),col,value); }
    private void text(float x,float y,int col,String value) { write(font,x,y,col,value); }
    private void small(float x,float y,int col,String value) { write(label,x,y,col,value); }
    private float snap(float v) { return round(v/pixel)*pixel; }
    private void rule(float x,float y,float end) { d.addRectFilled(snap(x),snap(y),snap(end),snap(y)+pixel,line); }
    private void box(float x,float y,float width,float height,int fill,int stroke) {
        float right=snap(x+width),bottom=snap(y+height);
        x=snap(x); y=snap(y);
        d.addRectFilled(x,y,right,bottom,stroke);
        d.addRectFilled(x+pixel,y+pixel,right-pixel,bottom-pixel,fill);
    }
    private boolean button(float x,float y,float width,float height,String value,boolean active,boolean enabled) {
        boolean hover = enabled && hit(x,y,width,height), down = hover && ImGui.isMouseDown(0);
        int fill = !enabled ? panel : active ? brass : hover ? card : panel;
        box(x,y,width,height,fill,hover ? ink : enabled && active ? brass : rim);
        if (!value.isEmpty()) {
            ImFont face=active?bold:font;
            String title=shorten(face,value,width-8);
            write(face,x+(width-width(face,title))/2,y+(height-face.getFontSize())/2+(down?1:0),!enabled?muted:active?bg:ink,title);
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
        if (tex != null) {
            float rx=r*min(1,tex.aspect),ry=r*min(1,1/tex.aspect);
            d.addImage(tex.texId,round(x-rx),round(y-ry),round(x+rx),round(y+ry),tex.u0,tex.v0,tex.u1,tex.v1,withAlpha(-1,alpha));
        } else small(x-width(label,"?")/2,y-label.getFontSize()/2,withAlpha(sub,alpha),"?");
    }
    private void commands() {
        d.addRectFilled(0,0,w,TOP,panel); rule(0,TOP-pixel,w);
        boolean wide=w>=1280;
        float start=w>=1480?RAIL:max(167,59+width(display,ui("Title")));
        if (tool(5,38,"Sidebar","",rail,true)) { prefs.sidebarPinned=!rail; savePrefs(); fit=true; }
        write(display,49,14,ink,ui("Title"));
        d.addLine(start,11,start,41,line);
        if (tool(start+5,37,"Back","",false,navigation.canBack())) history(false);
        if (tool(start+42,37,"Forward","",false,navigation.canForward())) history(true);
        float x=w-44;
        if (tool(x,38,"Close","",false,true)) KnoxQuestOverlay.setOpen(false);
        if (tool(x-=wide?112:40,wide?112:40,"Settings",wide?ui("Settings"):"",sheet==Panel.SETTINGS,true)) toggle(Panel.SETTINGS);
        if (tool(x-=wide?94:40,wide?94:40,"Guide",wide?ui("Guide"):"",sheet==Panel.GUIDE,true)) toggle(Panel.GUIDE);
        if (tool(x-=wide?156:40,wide?156:40,"Filter",wide?ui(s.filter().name()):"",sheet==Panel.FILTER || s.filter()!=Filter.ALL,true)) toggle(Panel.FILTER);
        if (tool(x-=wide?101:40,wide?101:40,"Search",wide?ui("Search"):"",searching,true)) { if (searching) closeSearch(); else find(); }
        if (tool(x-=40,40,"SmartPin","",false,chapter!=null)) { store.smartPin(chapter,prefs.autoPinLimit); pinFeedback=ImGui.getTime()+1.6; }
        String teams=ui("Teams")+(s.profile().invites().isEmpty()?"":"  "+s.profile().invites().size());
        if (tool(x-=124,124,"Teams",teams,sheet==Panel.TEAMS,store.active() && !s.profile().user().isEmpty())) {
            toggle(Panel.TEAMS); teamEntry=""; teamScroll=0; confirmDisband=0;
        }
        if (ImGui.getTime()<pinFeedback) hint=ui("Pinned")+"   "+s.pinnedQuestIds().size();
        boolean ready=store.active() && s.claimable()>0;
        String claim=ui(s.claimable()>1?"ClaimAll":"Claim")+(s.claimable()>1?"  "+s.claimable():"");
        float size=width(bold,claim)+50;
        if (tool(x-=size,size,"ClaimAll",claim,ready,ready)) intents.claimAll();
        if (hit(x,5,size,42)) hint=ui("CollectTip");
        start+=92;
        if (!store.active()) {
            String notice=ui(zombie.network.GameClient.client?"ServerMissing":"Preview");
            small(start,18,brass,shorten(label,notice,x-start-8));
            if (hit(start,0,x-start,TOP)) hint=notice;
        } else if (chapter!=null) {
            String title=tr(chapter.titleKey());
            for (var g:book.groups()) if (g.id().equals(chapter.groupId())) {
                String path=tr(g.titleKey());
                if (width(path)+width(bold,title)+44<x-start) {
                    text(start,17,muted,path); start+=width(path)+16;
                    glyph("Forward",start,26,muted); start+=16;
                }
                if (hit(start,0,x-start,TOP)) hint=path+" > "+title;
                break;
            }
            write(bold,start,17,ink,shorten(bold,title,x-start-8));
        }
    }
    private void toggle(Panel p) {
        if (searching) closeSearch();
        sheet=sheet==p?Panel.NONE:p;
        filtering=false;
    }
    private boolean tool(float x,float size,String name,String value,boolean active,boolean enabled) {
        boolean hover=hit(x,5,size,42), icon=value.isEmpty() || !(name.equals("Guide") || name.equals("Settings"));
        if (hover && enabled) d.addRectFilled(x,5,x+size,47,card);
        int tint=!enabled?muted:active?brass:ink;
        ImFont face=active?bold:font;
        String title=shorten(face,value,size-(icon?38:8));
        float start=x+(size-width(face,title)-(icon && !title.isEmpty()?28:0))/2;
        if (icon) glyph(name,start,26,tint);
        if (!title.isEmpty()) write(face,start+(icon?18:0),26-face.getFontSize()/2,tint,title);
        if (hover) hint=ui(name)+(name.equals("Search")?"   Ctrl+F":name.equals("Back")?"   Backspace":"");
        return enabled && pressed(hover);
    }
    private void glyph(String name,float x,float y,int c) {
        switch (name) {
            case "Sidebar" -> {
                d.addRect(x-9,y-10,x+9,y+10,c,1,0,1.6f); d.addLine(x-3,y-10,x-3,y+10,c,1.6f);
            }
            case "Back","Forward" -> {
                float a=name.equals("Back")?-1:1;
                d.addLine(x-3*a,y-6,x+3*a,y,c,1.8f); d.addLine(x-3*a,y+6,x+3*a,y,c,1.8f);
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
        d.addRectFilled(x,TOP,railWidth,h,panel); d.addLine(railWidth-1,TOP,railWidth-1,h,line);
        boolean many=book.chapters().size()>8;
        float top=TOP+(many?48:6),bottom=h-64;
        if (many) {
            box(x+10,TOP+9,RAIL-20,30,bg,filtering?brass:rim); glyph("Search",x+27,TOP+24,muted);
            small(x+44,TOP+17,filtering?ink:sub,chapterQuery.isEmpty()&&!filtering?ui("FindChapter"):shorten(label,chapterQuery,RAIL-91)+(filtering?"|":""));
            if (!chapterQuery.isEmpty()) glyph("Close",railWidth-25,TOP+24,muted);
            if (pressed(hit(x+10,TOP+9,RAIL-20,30))) {
                filtering=mx<railWidth-40;
                if (!filtering) chapterQuery="";
                railScroll=0;
            }
        } else { filtering=false; chapterQuery=""; }
        boolean inside=hit(x,top,RAIL,bottom-top);
        if (inside) railScroll=clamp(railScroll-wheel*50,0,railLimit);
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
                    boolean hover=inside && hit(x,y,RAIL,42);
                    d.addRectFilled(x,y,railWidth-1,y+42,hover?card:bg);
                    if (pressed(hover) && query.isEmpty()) {
                        if (!prefs.collapsedGroups.remove(group.id())) prefs.collapsedGroups.add(group.id());
                        savePrefs(); closed=!closed;
                    }
                    if (closed) glyph("Forward",railWidth-23,y+21,muted);
                    else { d.addLine(railWidth-28,y+19,railWidth-23,y+24,muted,1.6f); d.addLine(railWidth-23,y+24,railWidth-18,y+19,muted,1.6f); }
                    String title=tr(group.titleKey()).toUpperCase(Locale.ROOT);
                    write(display,x+16,y+9,ink,shorten(display,title,RAIL-54));
                    if (hover && width(display,title)>RAIL-54) hint=title;
                    y+=42; header=true;
                }
                if (closed) continue;
                boolean hover=inside && hit(x,y,RAIL,50);
                if (pressed(hover)) visit(c,null);
                boolean active=chapter==c;
                if (y+50>top && y<bottom) {
                    if (active || hover) d.addRectFilled(x,y,railWidth-1,y+50,card);
                    rule(x,y+50-pixel,railWidth-1);
                    String ratio=count.done()+" / "+count.total(),title=tr(c.titleKey());
                    float tx=railWidth-16-width(label,ratio);
                    ImFont face=active?bold:font;
                    icon(c.icon(),x+28,y+25,25,255);
                    write(face,x+54,y+16,active?brass:ink,shorten(face,title,tx-x-62));
                    small(tx,y+17,active || count.ready()>0?brass:muted,ratio);
                    if (hover && (count.ready()>0 || width(face,title)>tx-x-62)) hint=title+(count.ready()>0?"\n"+ui("READY")+": "+count.ready():"");
                }
                y+=50;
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
        String ratio=done+" / "+total;
        write(bold,x+16,bottom+14,ink,ui("Progress"));
        write(bold,railWidth-16-width(bold,ratio),bottom+14,ink,ratio); bar(x+16,bottom+42,RAIL-32,fraction,green);
    }
    private void scrollbar(float x,float y,float height,float pos,float limit) {
        if (limit<=0) return;
        float thumb=max(22,height*height/(height+limit)), top=y+(height-thumb)*pos/limit;
        d.addRectFilled(x,y,x+3,y+height,bg); d.addRectFilled(x,top,x+3,top+thumb,muted);
    }
    private void surface(float x,float y,float width,float height) {
        box(x,y,width,height,panel,rim);
    }
    private void heading(float x,float y,String title) { write(display,x,y,ink,title); }
    private String chapterTitle(String id) {
        for (var c:book.chapters()) if (c.id().equals(id)) return tr(c.titleKey());
        return "";
    }
    private void searchBox() {
        int rows=min(8,s.results().size());
        float x=w/2-285,y=TOP+49,height=95+max(1,rows)*44;
        d.addRectFilled(0,TOP,w,h,withAlpha(bg,148)); surface(x,y,570,height);
        glyph("Search",x+28,y+27,brass); text(x+51,y+19,ink,s.query().isEmpty()?ui("SearchHint"):shorten(s.query(),425)+"|");
        small(x+514,y+20,sub,Integer.toString(s.results().size())); d.addLine(x,y+53,x+570,y+53,line);
        searchOffset=(int)clamp(searchOffset-wheel,0,s.results().size()-rows);
        if (pressed(my>=TOP && !hit(x,y,570,height))) { closeSearch(); return; }
        if (rows==0) text(x+20,y+73,muted,ui("NoResults"));
        for (int i=0;i<rows;i++) {
            Quest q=book.quests().get(s.results().get(i+searchOffset)); float top=y+60+i*44;
            boolean hover=hit(x+9,top,552,42);
            if (hover || i==0) d.addRectFilled(x+9,top,x+561,top+42,card);
            icon(q.icon(),x+34,top+21,24,255); write(bold,x+57,top+13,i==0?brass:ink,shorten(bold,tr(q.titleKey()),276));
            small(x+343,top+14,sub,shorten(label,chapterTitle(q.chapterId()),180));
            status(s.state(q.id()),x+541,top+21,stateColor(s.state(q.id())));
            if (hover) hint=tr(q.titleKey())+"\n"+chapterTitle(q.chapterId());
            if (pressed(hover)) { select(q.id()); break; }
        }
        small(x+20,y+height-26,muted,ui("SearchKeys"));
    }
    private void popover() {
        float width=534,x=w-width-12,y=TOP+10,height=book.emergency().isEmpty()?445:486;
        int rows=max(1,min(6,(int)((h-y-112)/64)));
        if (sheet==Panel.FILTER) { x=w-327; width=216; height=214; }
        if (sheet==Panel.GUIDE) { width=680; height=486; x=(w-width)/2; y=(h+TOP-height)/2; d.addRectFilled(0,TOP,w,h,withAlpha(bg,155)); }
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
                    if (hover || f==s.filter()) d.addRectFilled(x,y,x+width,y+30,card);
                    text(x+12,y+7,f==s.filter()?brass:ink,ui(f.name()));
                    if (f==s.filter()) status(CLAIMED,x+width-15,y+15,brass);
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
                    box(x+2,y+7,42,42,well,rim); icon(item.item(),x+23,y+28,32,255);
                    String label=tr(item.labelKey())+"  ×"+item.count();
                    write(bold,x+54,y+9,ink,shorten(bold,label,width-201));
                    if (hit(x,y,width-140,57)) hint=label;
                    small(x+54,y+32,sub,ui("Cooldown")+"  "+duration(item.cooldownSeconds()));
                    if (remaining>0) {
                        String time=countdown(remaining);
                        write(bold,x+width-width(bold,time),y+19,sub,time);
                    } else if (button(x+width-139,y+12,130,33,ui("Take"),true,live))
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
            box(x,y+6,18,18,parseHexAbgr(profile.color(),brass),ink);
            write(bold,x+28,y+7,ink,shorten(bold,profile.name(),width-207));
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
            box(x,y,field,32,well,brass);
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
                    box(bx,y,32,32,parseHexAbgr(hex,brass),hover?ink:rim);
                    if (profile.color().equalsIgnoreCase(hex)) status(CLAIMED,bx+16,y+16,0xff121212);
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
            if (option(x,y,width,label,title.equals(profile.title()))) store.action("select_title",title);
            if (hit(x,y,width,31)) hint=label;
            y+=36;
        }
        d.popClipRect(); blocked=false;
    }
    private static <T> T next(List<T> options,T current) { return options.get((options.indexOf(current)+1)%options.size()); }
    private boolean option(float x,float y,float width,String value,boolean selected) {
        boolean hover=hit(x,y,width,31);
        if (hover || selected) d.addRectFilled(x,y,x+width,y+31,card);
        if (selected) status(CLAIMED,x+14,y+16,brass);
        ImFont face=selected?bold:font;
        write(face,x+29,y+7,selected?brass:ink,shorten(face,value,width-32));
        return pressed(hover);
    }
    private boolean setting(float x,float y,String key,String value) {
        text(x,y+8,sub,ui(key)); return button(x+250,y,250,31,value,false,!key.equals("Language") || !fonts.isEmpty());
    }
    private void settings(float x,float y,float width) {
        boolean clicked=click;
        for (int i=0;i<ClientPrefs.THEMES.size();i++) {
            String name=ClientPrefs.THEMES.get(i);
            if (option(x+(i%2)*252,y+(i/2)*34,248,ui(name),name.equals(prefs.themePreset)) && !name.equals(prefs.themePreset)) {
                prefs.themePreset=name;
                prefs.edgeStyle=name.equals("ftb_tactile")?"bezier":theme.edgeStyle();
            }
        }
        rule(x,y+72,x+width); y+=46;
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
        small(x,y+42,muted,ui("FontRestart"));
    }
    private void guide(float x,float y,float width) {
        int i=0;
        for (var state:QuestState.values()) {
            float v=y+17+33*i++;
            status(state,x+14,v,stateColor(state));
            text(x+37,v-8,sub,ui(state.name()));
        }
        d.addText(font,font.getFontSize(),x+204,y+6,ink,ui("Help"),width-210);
        d.addLine(x,y+178,x+width,y+178,line);
        y+=197;
        for(String key:List.of("GuideTasks","GuideRewards","GuideTeams")) {
            write(bold,x,y,ink,ui(key)); d.addText(font,font.getFontSize(),x+122,y,sub,ui(key+"Text"),width-122); y+=65;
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
        if (!fonts.isEmpty()) prefs.lang=russian?"RU":"EN";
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
        if (!interactive || s!=snap) update(snap);
        d=ImGui.getForegroundDrawList();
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
            int tint=withAlpha(ready ? brass:green,a);
            box(x,top,344,56,withAlpha(panel,a),withAlpha(rim,a));
            status(ready?COMPLETE_UNCLAIMED:CLAIMED,x+63,top+16,tint);
            icon(q.icon(),x+29,top+28,31,a); small(x+81,top+9,tint,ui(ready?"COMPLETE_UNCLAIMED":"Completed"));
            write(bold,x+55,top+28,withAlpha(ink,a),shorten(bold,tr(q.titleKey()),275)); y+=63;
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
        box(x,y,width,height,panel,editing ? brass:rim);
        heading(x+14,y+6,ui(editing?"MoveHUD":"Pinned")+"   /   "+s.pinnedQuestIds().size());
        for (int i=0;i<rows;i++) {
            var q=book.quests().get(s.pinnedQuestIds().get(i));
            float top=y+32+i*42;
            icon(q.icon(),x+26,top+17,24,255);
            text(x+49,top+3,ink,shorten(tr(q.titleKey()),145));
            var state=s.state(q.id());
            int tint=stateColor(state); float fraction=s.fraction(q);
            String pct=round(fraction*100)+"%";
            if (state!=LOCKED || !q.hideLockIcon()) status(state,x+207,top+12,tint);
            small(x+260-width(label,pct),top+4,tint,pct); bar(x+49,top+26,211,fraction,tint);
        }
    }
    private void tooltip(String value) {
        float size=label.getFontSize(),wrap=min(278,w-40), width=min(wrap,1+(float)ceil(label.calcTextSizeAX(size,Float.MAX_VALUE,wrap,value)))+24;
        float height=min(h-16,label.calcTextSizeAY(size,Float.MAX_VALUE,wrap,value)+22);
        float x=clamp(mx+width+26>w?mx-width-18:mx+18,8,w-width-8), y=clamp(my+height+26>h?my-height-18:my+18,8,h-height-8);
        box(x,y,width,height,card,rim);
        d.pushClipRect(x,y,x+width,y+height-5,true); d.addText(label,size,x+12,y+10,ink,value,wrap); d.popClipRect();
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
                chapter.zones().stream().filter(s::shown).toList(),right-left,h-TOP-FOOT);
        fit=false;
    }
    private void graph() {
        boolean over=hit(left,TOP,right-left,h-TOP-FOOT);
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
            float dx=mx-sx(n.x()),dy=my-sy(n.y()),bound=radius(n)+7;
            if (abs(dx)>bound || abs(dy)>bound || !shown(n)) continue;
            float distance=(float)hypot(dx,dy);
            if (distance==0 || distance<=extent(n,dx/distance,dy/distance)) hovered=n;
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
        d.pushClipRect(left,TOP,right,h-FOOT,true);
        int ordinal=0;
        for (var z : chapter.zones()) {
            if (!s.shown(z)) continue;
            ordinal++;
            float x=sx(z.x()),y=sy(z.y())-31,end=sx(z.x()+z.w());
            if (end<left || x>right || y+32<TOP || y>h || camera.getZoom()<=.48f || end-x<72) continue;
            String title=tr(z.labelKey()).toUpperCase(Locale.ROOT);
            int slash=title.indexOf('/');
            String number=(ordinal<10?"0":"")+ordinal;
            if (slash>0 && slash<7 && Character.isDigit(title.charAt(0))) {
                number=title.substring(0,slash).strip(); title=title.substring(slash+1).strip();
            }
            write(bold,x,y+5,muted,number);
            float tx=x+width(bold,number)+16;
            heading(tx,y,shorten(display,title,end-tx)); rule(x,y+31,end);
        }
        for (var e : chapter.edges()) edge(e);
        drawn=0;
        for (var n : chapter.nodes()) {
            float x=sx(n.x()),y=sy(n.y()),r=radius(n);
            if (!GraphCamera.isNodeVisible(x,y,r+86,left,TOP,right,h-FOOT) || !shown(n)) continue;
            drawNode(n,x,y,drawRadius(n),n==hovered); drawn++;
        }
        fade=reduced?0:max(0,fade-dt/.12f);
        if (fade>0) d.addRectFilled(left,TOP,right,h,withAlpha(bg,round(fade*205)));
        d.popClipRect();
        footer();
        if (targetId!=null) select(targetId);
        if (hovered!=null && !hovered.quest().id().equals(selected) && !ImGui.isMouseDown(0)) nodeTip(hovered);
    }
    private void zoom(float step) { goal=null; camera.zoomAtCursor(step,cx,cy,cx,cy); }
    private void footer() {
        float y=h-FOOT,mid=y+FOOT/2,x=max(left,TAB)+24,controls=right-253;
        d.addRectFilled(left,y,right,h,panel); rule(left,y,right);
        boolean tight=right-left<950;
        ImFont face=tight?label:bold;
        for (var state:List.of(CLAIMED,AVAILABLE,COMPLETE_UNCLAIMED,LOCKED)) {
            String title=ui(state==CLAIMED?"Progress":state.name());
            int tint=stateColor(state);
            status(state,x,mid,tint);
            write(face,x+16,mid-face.getFontSize()/2,tint,title);
            x+=width(face,title)+(tight?32:48);
        }
        if (controls-x>165) for (String key:List.of("F9","Esc","Ctrl+F")) {
            float size=width(label,key)+16;
            box(x,mid-12,size,24,well,rim); small(x+8,mid-label.getFontSize()/2,muted,key); x+=size+7;
        }
        String pct=round(camera.getZoom()*100)+"%";
        write(bold,controls+63-width(bold,pct)/2,mid-9,ink,pct);
        for (int dir=-1;dir<=1;dir+=2) {
            float center=controls+63+dir*45;
            boolean hover=hit(center-17,mid-17,34,34);
            if (hover) d.addRectFilled(center-17,mid-17,center+17,mid+17,card);
            d.addLine(center-7,mid,center+7,mid,ink,1.6f);
            if (dir>0) d.addLine(center,mid-7,center,mid+7,ink,1.6f);
            if (pressed(hover)) zoom(dir);
        }
        boolean over=hit(controls+130,mid-17,117,34);
        if (over) d.addRectFilled(controls+130,mid-17,controls+247,mid+17,card);
        text(controls+138,mid-9,ink,ui("Fit"));
        for (int a=-1;a<=1;a+=2) for (int b=-1;b<=1;b+=2) {
            float u=right-27+8*a,v=mid+8*b;
            d.addLine(u,v,u-5*a,v,ink,1.6f); d.addLine(u,v,u,v-5*b,ink,1.6f);
        }
        if (pressed(over)) fit=true;
    }
    private void status(QuestState state,float x,float y,int tint) {
        switch (state) {
            case CLAIMED -> { d.addLine(x-6,y,x-2,y+4,tint,2); d.addLine(x-2,y+4,x+6,y-4,tint,2); }
            case AVAILABLE -> glyph("Forward",x,y,tint);
            case COMPLETE_UNCLAIMED -> glyph("ClaimAll",x,y,tint);
            case LOCKED -> { d.addCircle(x,y-2,4,tint,18,1.7f); d.addRectFilled(x-6,y-1,x+6,y+6,tint); }
            case IN_PROGRESS -> { d.addLine(x-6,y-2,x+6,y-2,tint,2); d.addLine(x-6,y+3,x+1,y+3,tint,2); }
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
        return NodeShape.rim(q.shape(),dx,dy,r)*r+theme.borderThicknessPx()*.5f;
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
        if (hot) col=s.state(from).done()?green:brass;
        else if (focus!=null) col=color("edge_locked");
        float thick=max(1,theme.edgeThicknessPx()*detail)+(hot ? 1:0);
        boolean vertical=abs(dy)>abs(dx) && abs(dx)<radius(a)+radius(b)+25;
        boolean straight=prefs.edgeStyle.equals("straight") || vertical && prefs.edgeStyle.equals("bezier");
        float ax=straight ? dx/len : vertical?0:signum(dx), ay=straight ? dy/len : vertical?signum(dy):0;
        float start=extent(a,ax,ay),end=extent(b,-ax,-ay);
        if (len<=start+end) return;
        x+=ax*start; y+=ay*start; u-=ax*end; v-=ay*end;
        float mid=(x+u)/2;
        if (straight) d.addLine(x,y,u,v,col,thick);
        else if (vertical) {
            mid=(y+v)/2;
            d.addLine(x,y,x,mid,col,thick); d.addLine(x,mid,u,mid,col,thick); d.addLine(u,mid,u,v,col,thick);
        } else if (prefs.edgeStyle.equals("orthogonal")) {
            d.addLine(x,y,mid,y,col,thick); d.addLine(mid,y,mid,v,col,thick); d.addLine(mid,v,u,v,col,thick);
        } else d.addBezierCubic(x,y,mid,y,mid,v,u,v,col,thick,20);
        ax*=detail; ay*=detail;
        float bx=u-ax*9,by=v-ay*9;
        d.addTriangleFilled(u,v,bx-ay*5,by+ax*5,bx+ay*5,by-ax*5,col);
    }
    private void drawNode(Node n,float x,float y,float r,boolean hover) {
        Quest q=n.quest(); String id=q.id(); QuestState state=s.state(id);
        boolean active=id.equals(selected) || hover, large=!q.tier().equals("standard");
        boolean filtered=!active && !matches.contains(id);
        boolean outside=!active && !chain.contains(id);
        int alpha=filtered?58:outside?(int)(255-162*dim):255;
        int tint=filtered || outside && focus!=null?muted:stateColor(state);
        if (GraphCamera.compact(r)) {
            d.addCircleFilled(x,y,max(1.5f,r),active ? brass:tint,10);
            return;
        }
        if (q.optional()) for (int i=0;i<18;i++) {
            d.pathArcTo(x,y,r+10,i*TAU/18,(i+.57f)*TAU/18,3); d.pathStroke(tint,0,1.6f);
        }
        if (large || active) shape(q.shape(),x,y,r+5,0,active ? brass : tint,1.4f);
        shape(q.shape(),x,y,r,well,tint,theme.borderThicknessPx()+(state==COMPLETE_UNCLAIMED?1:0));
        float iy=q.shape().equals("heart")?y-2:y;
        float iconScale=switch(q.shape()) {
            case "diamond", "heart" -> .95f;
            case "pentagon", "gear" -> 1.1f;
            default -> 1.3f;
        };
        icon(q.icon(),x,iy,r*iconScale,state==LOCKED ? alpha*3/4 : alpha);
        if (state==IN_PROGRESS) {
            float end=TAU*s.fraction(q)-TAU/4;
            d.pathArcTo(x,y,r+6,-TAU/4,end,32); d.pathStroke(tint,0,3);
        }
        if (n.link()) {
            float lx=x-r-6,by=y-r;
            d.addRect(lx-7,by-1,lx+1,by+5,tint,1); d.addRect(lx-1,by-5,lx+7,by+1,tint,1);
        }
        boolean showLabel=active || prefs.showLabelsMode.equals("always") || prefs.showLabelsMode.equals("auto") && camera.getZoom()>.52f;
        boolean mark=state!=LOCKED || !q.hideLockIcon();
        if (!showLabel && mark) status(state,x+r+8,y-r,tint);
        if (showLabel) {
            float prefix=mark?23:0,limit=clamp(188*camera.getZoom(),92,206)-prefix, size=bold.getFontSize();
            String title=tr(q.titleKey()),second="";
            if (width(bold,title)>limit) {
                String first=shorten(bold,title,limit);
                int split=title.lastIndexOf(' ',first.length());
                if (split>0) { second=shorten(bold,title.substring(split+1),limit); title=title.substring(0,split); }
                else title=first;
            }
            float half=max(width(bold,title)+prefix,width(bold,second))/2;
            float top=y+max(r+(active||large?5:0),q.optional()?r+10:state==IN_PROGRESS?r+6:0)+10;
            d.addRectFilled(x-half-3,top-2,x+half+3,top+size*(second.isEmpty()?1:2)+2,bg);
            int color=active?brass:tint;
            float start=x-(width(bold,title)+prefix)/2;
            if (mark) status(state,start+7,top+size/2,color);
            write(bold,start+prefix,top,color,title);
            if (!second.isEmpty()) write(bold,x-width(bold,second)/2,top+size,color,second);
        }
    }
    private void shape(String shape,float x,float y,float r,int fill,int stroke,float thickness) {
        if (shape.equals("none")) return;
        if (shape.equals("circle")) {
            d.addCircleFilled(x,y,r,fill,40); d.addCircle(x,y,r,stroke,40,thickness); return;
        }
        if (shape.equals("square") || shape.equals("rsquare")) {
            float corner=shape.equals("square") ? 0:1;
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
    private void modal(Quest q) {
        float width=modalWidth(),x=(w-width)/2,height=modalHeight(q),y=(h+TOP-height)/2;
        var state=s.state(q.id());
        boolean backdrop=!blocked && my>=TOP && !overQuest();
        d.addRectFilled(0,TOP,w,h,withAlpha(0x00090605,153));
        if (pressed(backdrop)) { visit(chapter,null); return; }
        surface(x,y,width,height);
        int tint=stateColor(state);
        d.addRectFilled(x+pixel,y+pixel,x+width-pixel,y+85,card);
        d.addLine(x,y+85,x+width,y+85,line);
        box(x+17,y+14,58,58,well,rim); icon(q.icon(),x+46,y+43,44,255);
        float end=x+width-16;
        if (button(end-31,y+16,31,31,"×",false,true)) { visit(chapter,null); return; }
        end-=39;
        boolean pinned=s.pinnedQuestIds().contains(q.id());
        if (button(end-112,y+16,112,31,ui(pinned?"OnHud":"Pin"),false,true)) intents.pin(q.id());
        if (pinned) {
            status(CLAIMED,end-15,y+31,brass);
            if (hit(end-112,y+16,112,31)) hint=ui("Unpin");
        }
        end-=120;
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
        String title=tr(q.titleKey());
        heading(x+90,y+15,shorten(display,title,end-x-94));
        if (hit(x+90,y+15,end-x-94,30) && width(display,title)>end-x-94) hint=title;
        status(state,x+99,y+58,tint); write(bold,x+116,y+49,tint,ui(state.name()));
        float subtitle=x+132+width(bold,ui(state.name()));
        int remaining=s.remaining("r:"+q.id(),System.nanoTime());
        String repeat="";
        if (remaining>0) repeat=ui("Cooldown")+"  "+countdown(remaining);
        else if (q.repeatable()) repeat=ui(q.schedule().equals("none")?"REPEATABLE":q.schedule())
                +(q.cooldownSeconds()>0?"  /  "+duration(q.cooldownSeconds()):"");
        if (!repeat.isEmpty()) write(bold,x+width-20-width(bold,repeat),y+51,ink,repeat);
        small(subtitle,y+51,sub,shorten(label,q.subtitleKey().isEmpty()?chapterTitle(q.chapterId()):tr(q.subtitleKey()),x+width-subtitle-width(bold,repeat)-40));
        description(q,x+21,y+96,width-42);
        float a=x+20, taskWidth=round((width-66)*.545f), b=a+taskWidth+26, rewardWidth=x+width-20-b;
        float top=y+192, bottom=y+height-16;
        section(a,top-31,ui(q.tasks().stream().allMatch(t->t.type()==TaskType.ITEM || t.type()==TaskType.FLUID)?"Collect":"Tasks"),taskWidth);
        section(b,top-31,ui("Rewards"),rewardWidth);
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
    private float modalWidth() { return min(804,w-320); }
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
        float side=mx<x?x-mx:mx-x-width;
        if (side<0 || side>min(222,x-8) || my<y+128) return false;
        int rows=wingRows(wingIds(book.quests().get(selected),mx<x?-1:1).size(),y+128);
        return rows>0 && my<y+170+rows*52;
    }
    private int wingRows(int count,float top) { return min(count,max(1,(int)((h-top-54)/52))); }
    private List<String> wingIds(Quest q,int dir) {
        return (dir<0?q.dependencies():book.unlocks().getOrDefault(q.id(),List.of())).stream().filter(s.visible()::contains).toList();
    }
    private void wings(Quest q,float x,float y,float width) {
        float size=min(222,x-8);
        for (int dir=-1;dir<=1;dir+=2) {
            var ids=wingIds(q,dir);
            if (ids.isEmpty()) continue;
            float px=dir<0?x-size+pixel:x+width-pixel, py=y+128;
            int rows=wingRows(ids.size(),py);
            float height=42+rows*52;
            int offset=(int)clamp((dir<0?beforeOffset:afterOffset)-(hit(px,py,size,height)?wheel:0),0,ids.size()-rows);
            if (dir<0) beforeOffset=offset; else afterOffset=offset;
            surface(px,py,size,height);
            d.addRectFilled(px+pixel,py+pixel,px+size-pixel,py+40,card);
            write(bold,px+14,py+11,ink,ui(dir<0?"Requires":"Unlocks"));
            glyph(dir<0?"Back":"Forward",px+size-19,py+20,sub);
            for (int i=0;i<rows;i++) {
                var target=book.quests().get(ids.get(offset+i)); float top=py+41+i*52;
                boolean hot=hit(px+5,top,size-10,50);
                if (hot) d.addRectFilled(px+5,top,px+size-5,top+50,card);
                icon(target.icon(),px+23,top+24,24,255);
                var state=s.state(target.id());
                if (state!=LOCKED || !target.hideLockIcon()) status(state,px+size-20,top+24,stateColor(state));
                text(px+43,top+5,stateColor(state),shorten(tr(target.titleKey()),size-78));
                small(px+43,top+27,muted,shorten(label,chapterTitle(target.chapterId()),size-53));
                if (hot) hint=tr(target.titleKey())+"\n"+chapterTitle(target.chapterId());
                if (pressed(hot)) { select(target.id()); return; }
            }
            scrollbar(px+size-5,py+41,height-42,offset*52,(ids.size()-rows)*52);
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
            int col=link || span.color()!=0?brass:span.bold()?ink:sub;
            ImFont face=span.bold()?bold:font;
            String value=span.text();
            for (int i=0;i<value.length();) {
                int j=value.indexOf(' ',i);
                if (j==i) { if (px>x) px+=width(face," "); i++; continue; }
                if (j<0) j=value.length();
                String word=value.substring(i,j);
                if (px>x && px+width(face,word)>x+width-8) { px=x; py+=20; }
                if (width(face,word)>width-8) {
                    int end=value.offsetByCodePoints(i,1);
                    while (end<j && width(face,value.substring(i,end))<width-24) end=value.offsetByCodePoints(end,1);
                    j=end; word=value.substring(i,j);
                }
                float len=width(face,word);
                write(face,px,py,col,word);
                if (link) {
                    boolean hover=inside && hit(px,py,len+3,18);
                    d.addLine(px,py+17,px+len,py+17,hover?ink:brass,hover?2:1);
                    if (pressed(hover)) { d.popClipRect(); select(span.quest()); return; }
                }
                px+=len; i=j;
            }
        }
        d.popClipRect(); descLimit=max(0,py+descScroll+18-y-58);
        scrollbar(x+width-2,y,58,descScroll,descLimit);
    }
    private void section(float x,float y,String title,float width) {
        title=title.toUpperCase(Locale.ROOT);
        heading(x,y,title); rule(x+width(display,title)+14,y+13,x+width);
    }
    private void task(Quest q,TaskSpec t,float x,float y,float width) {
        var state=s.state(q.id()); int cur=s.value(q,t); boolean done=cur>=t.target();
        boolean check=t.type()==TaskType.CHECKMARK;
        box(x,y+7,48,48,well,rim);
        icon(t.icon().isEmpty()?q.icon():t.icon(),x+24,y+31,34,255);
        boolean manual=switch(t.type()) {
            case CHECKMARK, ITEM, FLUID -> true;
            case SKILL, STAGE, SURVIVE, VISIT -> q.repeatable();
            default -> false;
        };
        boolean enabled=store.active() && state!=LOCKED && (store.previewOnly()?check && state!=CLAIMED:manual && !done);
        float end=x+width;
        if (manual && (!done || enabled)) {
            end-=99;
            if (button(end,y+16,99,31,ui(store.previewOnly()&&check&&done?"Undo":t.consume()?"Submit":"Check"),false,enabled))
                intents.toggleCheck(q.id(),t.id());
        } else if (done) { status(CLAIMED,end-9,y+29,green); end-=22; }
        if (t.consume() && !done) cur=s.progress().getOrDefault("h:"+q.id()+":"+t.id(),cur);
        String number=cur+" / "+t.target();
        float tx=end-9-width(bold,number);
        write(bold,tx,y+22,done?green:ink,number);
        String title=t.labelKey().isEmpty()?ui(t.type().name()):tr(t.labelKey());
        String note=t.optional()?ui("OPTIONAL"):t.consume()?ui("Consume"):t.type()==TaskType.ITEM || t.type()==TaskType.FLUID?ui("Detect"):"";
        if (!t.bonusRewards().isEmpty()) {
            var bonus=t.bonusRewards().getFirst();
            note+="   +"+(bonus.type()==RewardType.XP?bonus.count()+" XP":t.bonusRewards().size()+" "+ui("Bonus"));
        }
        write(bold,x+60,y+(note.isEmpty()?22:10),ink,shorten(bold,title,tx-x-68));
        small(x+60,y+35,t.optional()?brass:muted,shorten(label,note,tx-x-68));
        if (hit(x,y,end-x,55)) {
            hint=title+(manual?"":"\n"+ui("TrackerTip"));
            for (var bonus:t.bonusRewards()) hint+="\n"+itemName(bonus);
        }
        if (!done && cur>0) bar(x,y+66,width,(float)cur/t.target(),ink);
        else rule(x,y+66,x+width);
    }
    private float rewards(Quest q,float x,float y,float width,float bottom) {
        var state=s.state(q.id()); boolean eligible=store.active() && state==COMPLETE_UNCLAIMED;
        int cols=max(1,(int)((width+10)/62)),slot=0;
        for (var r:s.rewards(q)) {
            if (r.type()==RewardType.CHOICE) {
                if (slot>0) { y+=64; slot=0; }
                var options=book.tables().get(r.tableId()).entries(); int chosen=s.choice(q,r);
                eligible &= chosen>=0 || s.claimed(q,r);
                write(bold,x,y+2,ink,ui("CHOICE"));
                if (chosen>=0) {
                    float tx=x+width-width(bold,ui("Selected"));
                    status(CLAIMED,tx-14,y+10,brass); write(bold,tx,y+2,brass,ui("Selected"));
                }
                y+=30;
                for (int i=0;i<options.size();i++) {
                    float px=x+slot*62;
                    tile(px,y,q,options.get(i),chosen==i,true);
                    if (r.teamReward() && hit(px,y,52,52)) hint+="\n"+ui("TeamReward");
                    if (state==COMPLETE_UNCLAIMED && !s.claimed(q,r) && pressed(hit(px,y,52,52))) intents.choose(q.id(),r.id(),i);
                    if (++slot==cols) { slot=0; y+=64; }
                }
                if (slot>0) { slot=0; y+=64; }
            } else if (r.type()==RewardType.XP) {
                if (slot>0) { y+=64; slot=0; }
                String value="+"+r.count()+" XP";
                write(bold,x+width-width(bold,value),y+5,ink,value);
                text(x,y+5,sub,shorten(perkName(r),width-width(bold,value)-12));
                if (hit(x,y,width,30)) hint=itemName(r)+(r.teamReward()?"\n"+ui("TeamReward"):"");
                y+=34;
            } else {
                tile(x+slot*62,y,q,r,false,false);
                if (r.teamReward() && hit(x+slot*62,y,52,52)) hint+="\n"+ui("TeamReward");
                if (++slot==cols) { slot=0; y+=64; }
            }
        }
        if (slot>0) y+=64;
        if (state==CLAIMED) return y;
        y=max(y+6,bottom-41);
        if (button(x,y,width,40,ui("Claim"),true,eligible)) intents.claim(q.id());
        return y+41;
    }

    private String perkName(RewardSpec r) {
        if (!r.labelKey().isEmpty()) return tr(r.labelKey());
        String perk=(String)r.params().get("perk"), key="IGUI_KnoxQuest_Perk_"+perk;
        if (book.en().containsKey(key)) return tr(key);
        String translated=tr("IGUI_perks_"+perk);
        return translated.equals("IGUI_perks_"+perk)?perk:translated;
    }
    private String itemName(RewardSpec r) {
        if (r.type()==RewardType.XP) return perkName(r)+"  +"+r.count()+" XP";
        if (!r.labelKey().isEmpty()) return tr(r.labelKey());
        if (r.type()==RewardType.ITEM) return textures.name((String)r.params().get("item"))+"  ×"+r.count();
        return ui(r.type().name());
    }
    private void tile(float x,float y,Quest q,RewardSpec r,boolean selected,boolean option) {
        boolean hover=hit(x,y,52,52);
        box(x,y,52,52,hover && option?card:well,selected?brass:hover?ink:rim);
        if (selected) d.addRect(x-1,y-1,x+53,y+53,brass,0,0,2);
        icon(r.icon().isEmpty()?q.icon():r.icon(),x+25,y+19,30,255);
        String count=switch(r.type()) {
            case ITEM -> Integer.toString(r.count()); case XP -> "+"+r.count()+" XP";
            case TITLE,RECIPE,TRAIT,STAGE,MAP_REVEAL -> "";
            default -> Integer.toString(book.tables().get(r.tableId()).rolls());
        };
        if (width(label,count)>45 && r.type()==RewardType.XP) count="+"+r.count();
        small(x+48-width(label,count),y+34,selected?brass:ink,count);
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
