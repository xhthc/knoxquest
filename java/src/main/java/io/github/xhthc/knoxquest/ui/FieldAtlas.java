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
    private static final float TOP = 46, RAIL = 264, TAU = (float)(PI * 2);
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
    private boolean rail = true, help, dev, reduced, blocked, click, editHud, moving;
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
    private float drawer, scroll, scrollLimit, railScroll, railLimit, dim, bump, wheel;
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
        else if (help) help = false;
        else if (selected != null) visit(chapter,null);
        else return false;
        return true;
    }
    void find() { searching = true; editHud = help = false; searchOffset = 0; store.search(Filter.ALL, ""); }
    private void closeSearch() { searching = false; store.search(store.getSnapshot().filter(), ""); }
    void type(int cp) {
        if (!searching || Character.isISOControl(cp)) return;
        var now = store.getSnapshot();
        if (now.query().length() < 60) store.search(now.filter(), now.query() + Character.toString(cp));
        searchOffset = 0;
    }
    void backspace() {
        if (!searching) { history(false); return; }
        var now = store.getSnapshot(); String q = now.query();
        if (!q.isEmpty()) store.search(now.filter(), q.substring(0,q.offsetByCodePoints(q.length(),-1)));
        searchOffset = 0;
    }
    void enter() {
        if (!searching) return;
        var hits = store.getSnapshot().results();
        if (searchOffset < hits.size()) select(hits.get(searchOffset));
    }
    float scale() { return prefs.uiScale; }
    void press(float x,float y) { queued=true; pressX=x; pressY=y; }
    boolean canPan() { return GraphCamera.canPan(textInput,searching) && !editHud && !help && selected==null; }
    void pan(int dx, int dy) {
        if (dx != 0 || dy != 0) { goal = null; camera.panByScreenDelta(dx*dt*510, dy*dt*510); }
    }
    private void select(String id) {
        if (!store.getSnapshot().visible().contains(id)) return;
        for (var c:book.chapters()) if (c.id().equals(book.quests().get(id).chapterId())) { visit(c,id); return; }
    }
    void history(boolean forward) {
        if (searching || editHud || help) return;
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
        if (id!=null) store.search(Filter.ALL, "");
        if (chapter!=c) switchTo(c);
        if (id!=null && prefs.collapsedGroups.remove(c.groupId())) savePrefs();
        selected = jump = id; scroll = scrollLimit = 0;
    }
    private void switchTo(Chapter c) {
        if (chapter != null) store.remember(chapter.id(),camera.position());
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
        if (selected != null && !s.visible().contains(selected)) selected = jump = null;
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
        drawer += ((selected == null ? 0 : min(420,w*.49f))-drawer)*ease;
        left = rail && w-drawer > 660 ? RAIL : 0;
        right = w-drawer; cx = (left+right)/2; cy = (TOP+h)/2;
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
            hint = null; blocked = (searching || help || editHud) && my >= TOP;
            if (left > 0) sidebar();
            if (chapter != null) graph();
            else text(30,TOP+30,sub,ui("Empty"));
            if (selected != null && drawer > 1) dossier(book.quests().get(selected));
            blocked = false;
            commands();
            if (searching) searchBox();
            if (help) helpBox();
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
    private String tr(String key) { return book.tr(key,russian); }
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
        box(x,top,width,height,fill,!enabled ? line : hover ? ink : active ? brass : rim,height/3);
        if (!value.isEmpty()) {
            String label = shorten(value,width-8);
            text(x+(width-width(label))/2,top+(height-ImGui.getFontSize())/2,!enabled ? muted : active && !down ? bg : ink,label);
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
        if (button(10,8,34,30,"",false,true)) { prefs.sidebarPinned=!rail; savePrefs(); }
        for (int i=-1;i<=1;i++) d.addLine(19,23+i*5,35,23+i*5,ink,1.6f);
        float x = w-43;
        if (button(x,8,33,30,"×",false,true)) KnoxQuestOverlay.setOpen(false);
        if (button(x-=39,8,33,30,"?",help,true)) { help = !help; if (searching) closeSearch(); }
        if (button(x-=68,8,62,30,"Ctrl+R",false,true)) KnoxQuestOverlay.reloadData();
        if (button(x-=45,8,39,30,russian ? "RU":"EN",false,true)) { russian=!russian; savePrefs(); }
        if (button(x-=56,8,50,30,"HUD",prefs.pinnedHudVisible,true)) {
            prefs.pinnedHudVisible=!prefs.pinnedHudVisible; editHud=false; savePrefs();
        }
        x -= 9;
        if (w >= 1120) {
            for (Filter f : List.of(Filter.OPTIONAL,Filter.ACTIVE,Filter.READY,Filter.ALL)) {
                String label = ui(f.name()); float size = width(label)+20;
                if (button(x-=size+4,8,size,30,label,s.filter()==f,true)) store.search(f,s.query());
            }
        } else if (button(x-=98,8,92,30,ui(s.filter().name()),false,true)) {
            store.search(Filter.values()[(s.filter().ordinal()+1)%4],s.query());
        }
        float searchW = w>=1120 ? 121 : 63;
        if (button(x-=searchW+8,8,searchW,30,w>=1120 ? ui("Search")+"  Ctrl+F" : "Ctrl+F",searching,true)) {
            if (searching) closeSearch(); else find();
        }
        float claimW = w<900 ? 104 : 148;
        if (button(x-=claimW+8,8,claimW,30,ui("ClaimAll")+(s.claimable()>0 ? "      " : ""),true,s.claimable()>0)) intents.claimAll();
        if (s.claimable()>0) {
            d.addCircleFilled(x+claimW-17,23,11,bg);
            String n = Integer.toString(s.claimable()); small(x+claimW-17-width(n)*.42f,16,brass,n);
        }
        if (chapter != null && x>94) {
            icon(chapter.icon(),68,23,23,255);
            String title = shorten(tr(chapter.titleKey()),x-96);
            text(89,15,ink,title);
            float start = 107+width(title);
            if (x-start>90) for (var g : book.groups()) if (g.id().equals(chapter.groupId()))
                small(start,16,muted,shorten("/   "+tr(g.titleKey()),x-start-8));
        }
    }
    private void sidebar() {
        d.addRectFilled(0,TOP,RAIL,h,panel); d.addLine(RAIL-1,TOP,RAIL-1,h,line);
        float bottom = h-89;
        if (hit(0,TOP,RAIL,bottom-TOP)) railScroll = clamp(railScroll-wheel*42,0,railLimit);
        d.pushClipRect(0,TOP,RAIL,bottom,true);
        float y = TOP+27-railScroll;
        d.addCircle(32,y,13,rim,28,1);
        d.addTriangleFilled(37,y-15,33,y+1,28,y-1,brass);
        d.addTriangleFilled(27,y+15,31,y-1,36,y+1,sub);
        d.addCircleFilled(32,y,2,ink);
        text(56,y-8,brass,"KNOX  /  FIELD ATLAS");
        d.addLine(17,y+25,247,y+25,line);
        y+=40;
        int done = 0,total = 0,ready = 0;
        for (var group : book.groups()) {
            boolean closed = prefs.collapsedGroups.contains(group.id());
            boolean hover = my >= TOP && my<bottom && hit(8,y,248,32);
            if (hover) d.addRectFilled(8,y,256,y+32,card,5);
            if (pressed(hover)) { if (!prefs.collapsedGroups.remove(group.id())) prefs.collapsedGroups.add(group.id()); savePrefs(); }
            int tint = group.accent();
            if (closed) d.addTriangleFilled(19,y+11,26,y+16,19,y+21,tint);
            else d.addTriangleFilled(17,y+13,27,y+13,22,y+20,tint);
            float tx=38;
            for (char ch : tr(group.titleKey()).toUpperCase(Locale.ROOT).toCharArray()) {
                String letter=String.valueOf(ch); small(tx,y+9,tint,letter); tx+=width(letter)*.9f+1.1f;
            }
            y+=38;
            for (var c : book.chapters()) if (c.groupId().equals(group.id())) {
                var count=s.counts().get(c.id()); done+=count.done(); total+=count.total(); ready+=count.ready();
                if (closed || !shown(c)) continue;
                hover = my>=TOP && my<bottom && hit(0,y,RAIL,52);
                if (pressed(hover)) visit(c,null);
                boolean active = chapter == c;
                if (active || hover) d.addRectFilled(8,y,256,y+48,hover ? line : card,5);
                if (active) d.addRectFilled(8,y+5,11,y+43,brass,2);
                icon(c.icon(),32,y+22,22,255);
                text(52,y+14,active ? ink : sub,shorten(tr(c.titleKey()),143));
                String ratio=count.done()+"/"+count.total(); small(239-width(ratio)*.88f,y+15,sub,ratio);
                if (count.ready()>0) d.addCircleFilled(248,y+22,3+pulse,brass);
                bar(52,y+41,187,(float)count.done()/max(1,count.total()),green);
                y+=52;
            }
            y+=16;
        }
        railLimit=max(0,y+railScroll-bottom); railScroll=min(railScroll,railLimit);
        d.popClipRect();
        box(12,bottom+3,240,73,card,line,7);
        small(25,bottom+14,sub,ui("Progress")); text(25,bottom+35,ink,done+" / "+total);
        if (ready>0) small(117,bottom+35,brass,ui("READY")+"  "+ready);
        bar(25,bottom+61,214,(float)done/max(total,1),green);
    }

    private void searchBox() {
        int rows = min(8,s.results().size());
        float x = w/2-222, y = TOP+10;
        box(x,y,444,62+rows*36,panel,brass,8);
        text(x+15,y+17,ink,shorten(s.query(),330)+"|");
        small(x+375,y+18,brass,Integer.toString(s.results().size()));
        searchOffset = (int)clamp(searchOffset-wheel,0,s.results().size()-rows);
        if (pressed(!hit(x,y,444,62+rows*36) && my>TOP)) { closeSearch(); return; }
        for (int i=0;i<rows;i++) {
            Quest q=book.quests().get(s.results().get(i+searchOffset)); float top=y+48+i*36;
            boolean hover=hit(x+8,top,428,34);
            if (hover || i==0) d.addRectFilled(x+8,top,x+436,top+34,hover ? line : card,4);
            icon(q.icon(),x+29,top+17,20,255);
            text(x+50,top+9,ink,shorten(tr(q.titleKey()),211));
            for (var c : book.chapters()) if (c.id().equals(q.chapterId())) small(x+270,top+10,sub,shorten(tr(c.titleKey()),160));
            if (pressed(hover)) { select(q.id()); break; }
        }
    }
    private void helpBox() {
        float x=w-390, y=TOP+10;
        box(x,y,378,244,panel,rim,9);
        text(x+16,y+14,brass,"KNOX  /  FIELD ATLAS");
        d.addText(font,15,x+16,y+44,ink,ui("Help"),343);
        if (button(x+16,y+161,346,30,ui("Motion"),reduced,true)) { prefs.reducedMotion=!reduced; savePrefs(); }
        if (button(x+16,y+199,346,30,ui("MoveHUD"),false,prefs.pinnedHudVisible && !s.pinnedQuestIds().isEmpty())) {
            help=false; editHud=true;
        }
        if (pressed(my>TOP && !hit(x,y,378,244))) help=false;
    }

    void loadPrefs(Path file) {
        prefsFile=file;
        var b=store.getSnapshot().book();
        prefs.lang=russian?"RU":"EN"; prefs.reducedMotion=b.theme().reducedMotionDefault(); prefs.edgeStyle=b.theme().edgeStyle();
        for (var g:b.groups()) if (g.defaultCollapsed()) prefs.collapsedGroups.add(g.id());
        prefs=ClientPrefs.load(file,prefs); russian=prefs.lang.equals("RU");
    }
    private void savePrefs() {
        prefs.lang=russian?"RU":"EN";
        try { if (prefsFile!=null) prefs.save(prefsFile); }
        catch (IOException | RuntimeException ex) { System.err.println("[KnoxQuest] Cannot save HUD settings: "+ex); }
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
        if (interactive && (searching || editHud)) return;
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
            box(x,top,344,56,withAlpha(panel,a),tint,8);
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
        box(x,y,width,height,withAlpha(panel,232),editing ? brass:rim,8);
        small(x+14,y+10,brass,ui(editing?"MoveHUD":"Pinned")+"   /   "+s.pinnedQuestIds().size());
        for (int i=0;i<rows;i++) {
            var q=book.quests().get(s.pinnedQuestIds().get(i));
            float top=y+32+i*42;
            icon(q.icon(),x+26,top+17,24,255);
            text(x+49,top+3,ink,shorten(tr(q.titleKey()),161));
            int tint=stateColor(s.state(q.id())); float fraction=s.fraction(q);
            small(x+221,top+4,tint,round(fraction*100)+"%"); bar(x+49,top+26,211,fraction,tint);
        }
    }
    private void tooltip(String value) {
        float height=font.calcTextSizeAY(15,Float.MAX_VALUE,278,value)+22;
        float x=clamp(mx+320>w-8?mx-320:mx+18,8,w-310), y=clamp(my+height+26>h?my-height-18:my+18,8,h-height-8);
        for (int i=3;i>0;i--) d.addRectFilled(x-2*i,y-i,x+302+2*i,y+height+3*i,withAlpha(0,39),8);
        box(x,y,302,height,card,rim,7); d.addText(font,15,x+12,y+10,ink,value,278);
    }

    private float sx(float x) { return camera.worldToScreenX(x,cx); }
    private float sy(float y) { return camera.worldToScreenY(y,cy); }
    private float radius(Node n) { return theme.baseNodeSizePx()*.5f*n.quest().scale()*camera.getZoom(); }
    private void center(float x,float y,float zoom) {
        float scale=GraphCamera.WORLD_UNIT_PX*zoom;
        goal=new Camera(-x*scale,-y*scale,zoom);
    }
    private void frameChapter() {
        goal=GraphCamera.fit(chapter.nodes().stream().filter(n -> s.visible().contains(n.quest().id())).toList(),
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
            if (dx*dx+dy*dy <= r*r && s.visible().contains(n.quest().id())) hovered=n;
        }
        if (over && hovered==null && ImGui.isMouseDoubleClicked(0)) { fit=true; selected=null; click=false; }
        String targetId=null;
        if (pressed(over)) {
            if (hovered!=null) targetId=hovered.quest().id();
            else { selected=null; dragging=true; }
        }
        if (over && ImGui.isMouseClicked(2)) dragging=true;
        if (dragging) {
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
            float x=sx(z.x()),y=sy(z.y()),end=sx(z.x()+z.w()),bottom=sy(z.y()+z.h());
            if (end<left || x>right || bottom<TOP || y>h) continue;
            box(x,y,end-x,bottom-y,withAlpha(z.tint(),13),withAlpha(z.tint(),110),13);
            d.addLine(x+12,y,x+42,y,z.tint(),2);
            if (camera.getZoom()>.48f) small(x+14,y+11,z.tint(),shorten(tr(z.labelKey()).toUpperCase(Locale.ROOT),end-x-25));
        }
        for (var e : chapter.edges()) edge(e);
        drawn=0;
        for (var n : chapter.nodes()) {
            float x=sx(n.x()),y=sy(n.y()),r=radius(n);
            if (!GraphCamera.isNodeVisible(x,y,r+86,left,TOP,right,h) || !s.visible().contains(n.quest().id())) continue;
            drawNode(n,x,y,drawRadius(n),n==hovered); drawn++;
        }
        box(pillX,pillY,207,43,panel,line,18);
        if (button(pillX+7,pillY+6,30,31,"-",false,camera.getZoom()>GraphCamera.MIN_ZOOM)) zoom(-1);
        text(pillX+47,pillY+13,ink,round(camera.getZoom()*100)+"%");
        if (button(pillX+98,pillY+6,30,31,"+",false,camera.getZoom()<GraphCamera.MAX_ZOOM)) zoom(1);
        if (button(pillX+134,pillY+6,65,31,ui("Fit"),false,true)) fit=true;
        if (!russian) {
            float x=pillX+148,y=pillY+22;
            d.addLine(x-6,y,x,y-6,ink,1.4f); d.addLine(x,y-6,x+6,y,ink,1.4f); d.addRect(x-4,y,x+4,y+5,ink);
        }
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
        if (!s.visible().contains(from) || !s.visible().contains(to)) return;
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
            float top=y+extent(n,0,1)+7;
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

    private void dossier(Quest q) {
        float width=min(420,w*.49f), x=right+19, inner=width-38;
        String id=q.id(); QuestState state=s.state(id);
        d.addRectFilled(right,TOP,w,h,panel); d.addLine(right,TOP,right,h,rim);
        box(x,TOP+18,50,50,bg,line,8); icon(q.icon(),x+25,TOP+43,36,255);
        boolean pinned=s.pinnedQuestIds().contains(id);
        if (button(x+inner-102,TOP+18,65,29,ui(pinned?"Unpin":"Pin"),pinned,true)) intents.pin(id);
        if (button(x+inner-31,TOP+18,31,29,"×",false,true)) { selected=null; return; }
        d.addText(font,theme.titleSizePx(),x+61,TOP+16,ink,shorten(tr(q.titleKey()),(inner-171)*ImGui.getFontSize()/theme.titleSizePx()));
        chip(x+61,TOP+45,state);
        float start=TOP+84;
        d.addLine(right,start,w,start,line);
        boolean inside=hit(right,start,drawer,h-start);
        if (inside) scroll=clamp(scroll-wheel*42,0,scrollLimit);
        boolean prior=blocked; blocked=!inside;
        d.pushClipRect(right,start,w,h,true);
        float y=start+17-scroll;
        if (dev) {
            small(x,y,muted,"ID: "+id+"   /   Shape: "+q.shape()); y+=25;
            if (button(x,y,inner,30,"[DEV] Toggle completion",false,state!=LOCKED)) intents.preview(id);
            y+=46;
        }
        if (!q.subtitleKey().isEmpty()) { text(x,y,brass,shorten(tr(q.subtitleKey()),inner)); y+=29; }
        String desc=tr(q.descKey());
        d.addText(font,16,x,y,sub,desc,inner);
        y+=font.calcTextSizeAY(16,Float.MAX_VALUE,inner,desc)+26;
        section(x,y,ui("Tasks"),inner); y+=28;
        for (var t:q.tasks()) {
            boolean check=t.type()==TaskType.CHECKMARK; int cur=s.value(q,t);
            box(x,y,inner,78,card,line,7); box(x+10,y+13,38,38,bg,rim,5);
            icon(t.icon().isEmpty()?q.icon():t.icon(),x+29,y+32,28,255);
            String label=t.labelKey().isEmpty()?ui(t.type().name()):tr(t.labelKey());
            float space=inner-(check?165:74);
            text(x+59,y+12,ink,shorten(label,space));
            small(x+59,y+37,sub,ui(t.optional()?"OPTIONAL":t.consume()?"Consume":"Detect")+"    "+cur+" / "+t.target());
            if (check && button(x+inner-99,y+16,88,31,ui(cur>0?"Undo":"Check"),cur>0,state!=LOCKED && state!=CLAIMED)) intents.toggleCheck(id,t.id());
            bar(x+12,y+65,inner-24,(float)cur/t.target(),cur>=t.target()?green:blue);
            if (hit(x,y,inner,78) && width(label)>space) hint=label;
            y+=86;
        }
        y+=15; section(x,y,ui("Rewards"),inner); y+=31;
        boolean eligible=state==COMPLETE_UNCLAIMED;
        int cols=max(1,(int)(inner/58)), slot=0;
        for (var reward:s.rewards(q)) {
            if (reward.type()==RewardType.CHOICE) {
                if (slot>0) { y+=59; slot=0; }
                small(x,y,brass,ui("CHOICE")); y+=24;
                var options=book.tables().get(reward.tableId()).entries();
                int chosen=s.choice(q,reward);
                eligible &= chosen>=0;
                for (int i=0;i<options.size();i++) {
                    float px=x+slot*58;
                    tile(px,y,q,options.get(i),chosen==i,true);
                    if (state==COMPLETE_UNCLAIMED && pressed(hit(px,y,48,48))) intents.choose(id,reward.id(),i);
                    if (++slot==cols) { slot=0; y+=59; }
                }
                if (slot>0) { slot=0; y+=59; }
            } else {
                tile(x+slot*58,y,q,reward,false,false);
                if (++slot==cols) { slot=0; y+=59; }
            }
        }
        if (slot>0) y+=59;
        if (button(x,y+5,inner,39,ui(state==CLAIMED?"CLAIMED":"Claim"),true,eligible)) intents.claim(id);
        y=connections(x,y+68,inner,ui("Requires"),q.dependencies());
        y=connections(x,y,inner,ui("Unlocks"),book.unlocks().getOrDefault(id,List.of()));
        scrollLimit=max(0,y+scroll+16-h);
        if (scrollLimit>0) {
            float track=h-start, thumb=track*track/(track+scrollLimit), top=start+(track-thumb)*scroll/scrollLimit;
            d.addRectFilled(w-6,top,w-3,top+thumb,rim,2);
        }
        d.popClipRect(); blocked=prior;
    }
    private void section(float x,float y,String title,float width) {
        String label=title.toUpperCase(Locale.ROOT); small(x,y,sub,label); d.addLine(x+width(label)+10,y+8,x+width,y+8,line);
    }
    private float connections(float x,float y,float inner,String title,List<String> ids) {
        boolean first=true; float px=x;
        for (String id : ids) if (s.visible().contains(id)) {
            if (first) { section(x,y,title,inner); first=false; y+=26; }
            String label=tr(book.quests().get(id).titleKey()); float size=min(inner,width(label)+26);
            if (px+size>x+inner) { px=x; y+=37; }
            if (button(px,y,size,30,label,false,true)) select(id);
            px+=size+7;
        }
        return first ? y : y+49;
    }
    private String itemName(RewardSpec r) {
        if (!r.labelKey().isEmpty()) return tr(r.labelKey());
        if (r.type()==RewardType.XP) return r.params().get("perk")+"  +"+r.count()+" XP";
        if (r.type()==RewardType.ITEM) return textures.name((String)r.params().get("item"))+"  ×"+r.count();
        return ui(r.type().name());
    }
    private void tile(float x,float y,Quest q,RewardSpec r,boolean selected,boolean option) {
        boolean hover=hit(x,y,48,48);
        if (selected) d.addRect(x-3,y-3,x+51,y+51,brass,7,0,2);
        box(x,y,48,48,hover && option ? line:bg,hover ? ink:selected ? brass:stateColor(s.state(q.id())),5);
        icon(r.icon().isEmpty()?q.icon():r.icon(),x+23,y+22,32,255);
        String count=Integer.toString(r.count());
        d.addRectFilled(x+40-width(count),y+30,x+47,y+47,bg,3); small(x+44-width(count),y+31,ink,count);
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
