package io.github.xhthc.knoxquest.ui;

import imgui.*;
import imgui.flag.*;
import io.github.xhthc.knoxquest.core.*;
import io.github.xhthc.knoxquest.ui.fx.*;
import static io.github.xhthc.knoxquest.ui.fx.SpringMotion.*;
import io.github.xhthc.knoxquest.runtime.ItemTextureCache;
import io.github.xhthc.knoxquest.runtime.ItemLookup;
import java.nio.file.Path;
import java.io.IOException;
import java.util.*;
import static io.github.xhthc.knoxquest.core.QuestModel.*;
import static io.github.xhthc.knoxquest.core.QuestModel.QuestState.*;
import static java.lang.Math.*;

/** Atlas geometry is in logical window pixels. Only the host touches GLFW or GL state. */
final class FieldAtlas {
    private static final float RAIL=254, TAB=18, TOOLS=38, TAU=(float)(PI*2);
    private enum Panel { NONE, FILTER, SETTINGS, GUIDE, EMERGENCY, TEAMS, PINS, COLLECT }
    private Panel sheet=Panel.NONE;
    private final SnapshotStore store;
    private final ProgressStore intents;
    final ItemTextureCache textures;
    final ItemInspector inspector=new ItemInspector(this);
    int inspectKey;
    final GraphCamera camera = new GraphCamera();
    private final ImGuiFx fxDraw=new ImGuiFx();
    private final QuestFxLayer fx=new QuestFxLayer();
    private final Spring1D railSpring=new Spring1D(RAIL,OMEGA_SIDEBAR), modalSpring=new Spring1D(0,OMEGA_MODAL);
    private final Spring2D panSpring=new Spring2D(0,0,OMEGA_CAMERA);
    private final Spring1D zoomSpring=new Spring1D(1,OMEGA_CAMERA);
    private final GraphCamera targetCamera=new GraphCamera();
    private final float[] edgeX=new float[21],edgeY=new float[21];
    private final Map<Object,Spring1D> progress=new IdentityHashMap<>();
    private float modalAge, modalSize=1;
    private RenderSnapshot previous;
    AtlasEditor editor;
    PackDialog packs;
    private double toastUntil;
    private String toast;
    void toast(String message) { toast=message; toastUntil=ImGui.getTime()+3.6; }
    String currentPack() {
        if (editor!=null) return editor.pack;
        if (chapter!=null) for (var group:book.groups()) if (group.id().equals(chapter.groupId())) return group.packId();
        return null;
    }
    boolean menuEdit() { return prefs.menuEdit(inGame,multiplayer); }
    private boolean canSubmit() { return store.active() && (store.previewOnly() || catalogReady); }
    boolean mayEdit(LiveProgressStore live) { return menuEdit() || inGame && live.canEdit() && live.ready(); }
    void worldHint() { hint=ui("EditorWorldOnly"); }
    Map<String,String> items=Map.of();
    List<String> perks=List.of();
    void refreshNames() {
        textures.clear(); items=Map.of(); perks=List.of();
        if (editor!=null && inGame) store.action("local_editor_catalog","");
    }
    boolean rightAlt,context;
    private long session;
    private boolean catalogReady;
    private Navigation navigation=new Navigation();
    private RenderSnapshot s;
    private RenderSnapshot collectFrame;
    private boolean chapterOnly;
    private Quest collectQuest;
    private RewardSpec collectReward;
    private float collectX,collectY;
    Book book;
    private ThemeData theme;
    Chapter chapter;
    private String selected, jump, focus, hint;
    private Camera goal;
    private boolean cameraDirty;
    private Set<String> chain = Set.of(), matches = Set.of();
    boolean blocked,click;
    private boolean rail=true, dev, reduced, editHud, moving, filtering, sidebarDrag;
    private String chapterQuery="", richText;
    private String teamEntry="";
    private float teamScroll, collectScroll, collectLimit;
    private float sheetScroll, welcomeScroll, welcomeLimit;
    float tipScroll,tipLimit;
    private double confirmDisband;
    private List<Markup.Span> spans=List.of();
    private int beforeOffset, afterOffset, emergencyOffset;
    private float railWidth=RAIL, fade, descScroll, descLimit, bodyScroll, bodyLimit;
    private double pinFeedback,confirmReset;
    private ClientPrefs prefs=new ClientPrefs();
    private Map<String,Integer> palette;
    private final Map<String,Integer> edges=new HashMap<>();
    private float edgeOpacity;
    private boolean textInput,queued;
    private float pressX,pressY;
    private String previousTip;
    private double tipStart;
    private long lastNotification;
    private Node hovered;
    private Path prefsFile;
    private float dragX,dragY;
    boolean dragging, searching, fit;
    boolean inGame, multiplayer;
    String gameLanguage="EN",language="EN";
    private final LanguageMenu settingsLanguage=new LanguageMenu();
    boolean canOpen() { return prefs.canOpen(inGame); }
    boolean details() { return ItemInspection.details(ImGui.getIO().getKeyShift(),editor!=null,dev); }
    private int searchOffset, drawn;
    private float railScroll, railLimit, dim, bump;
    float w,h,left,right,cx,cy,mx,my,dt,ease,pixel,wheel;
    int bg,panel,card,well,iconWell,line,rim,ink,sub,muted,brass,green;
    ImDrawList d;
    Map<String,KnoxQuestOverlay.Faces> fonts=Map.of();
    ImFont font,bold,display,label;

    KnoxQuestOverlay.Faces faces() { return fonts.get(prefs.themePreset); }

    FieldAtlas(SnapshotStore store, ItemTextureCache textures) {
        this.store = store; this.intents = store; this.textures = textures;
    }

    boolean escape() {
        if (prefs.dismissWelcome()) {
            queued=context=click=false; inspectKey=0; KnoxQuestOverlay.discardClicks();
            savePrefs(); return true;
        }
        if (packs!=null) { packs=null; queued=context=false; KnoxQuestOverlay.discardClicks(); return true; }
        if (settingsLanguage.open) { settingsLanguage.open=false; return true; }
        if (inspector.escape()) { queued=context=false; KnoxQuestOverlay.discardClicks(); return true; }
        if (editor!=null) { editor.escape(); return true; }
        if (editHud) editHud=moving=false;
        else if (searching) closeSearch();
        else if (sheet!=Panel.NONE) sheet=Panel.NONE;
        else if (filtering) { filtering=false; chapterQuery=""; }
        else if (selected != null) visit(chapter,null);
        else return false;
        return true;
    }
    void find() {
        if (prefs.welcomeOpen || inspector.modal() || packs!=null) return;
        searching=true; filtering=editHud=moving=false; sheet=Panel.NONE; searchOffset=0; store.search(Filter.ALL, "");
    }
    private void closeSearch() { searching = false; store.search(store.getSnapshot().filter(), ""); }
    void type(int cp) {
        if (Character.isISOControl(cp)) return;
        if (packs!=null) { packs.type(cp); return; }
        if (inspector.modal()) { inspector.type(cp); return; }
        if (editor!=null) { editor.type(cp); return; }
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
        if (packs!=null) { packs.backspace(); return; }
        if (inspector.modal()) { inspector.backspace(); return; }
        if (editor!=null) { editor.backspace(); return; }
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
        if (packs!=null) { packs.enter(); return; }
        if (inspector.modal()) { inspector.blur(); return; }
        if (editor!=null) { editor.enter(); return; }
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
    String toggleKey() { return prefs.toggleKey; }
    boolean typing() { return packs!=null || textInput || inspector.typing() || searching || filtering || sheet==Panel.TEAMS || editor!=null && editor.modal(); }
    void press(float x,float y) { queued=true; pressX=x; pressY=y; }
    void context(float x,float y) { context=true; press(x,y); }
    void requestHere() { if (inGame && editor!=null && editor.allowed()) store.action("local_editor_here",""); }
    boolean canPan() { return !prefs.welcomeOpen && packs==null && (editor==null || !editor.modal()) && GraphCamera.canPan(textInput,searching || filtering) && !editHud && sheet==Panel.NONE && selected==null; }
    void pan(int dx, int dy) {
        if (dx!=0 || dy!=0) {
            if (goal==null) { startTravel(); goal=camera.position(); }
            goal=new Camera(goal.panX()+dx*dt*510,goal.panY()+dy*dt*510,goal.zoom());
        }
    }
    private void select(String id) {
        if (!store.getSnapshot().visible().contains(id)) return;
        for (var c:book.chapters()) if (c.id().equals(book.quests().get(id).chapterId())) { visit(c,id); return; }
    }
    void history(boolean forward) {
        if (prefs.welcomeOpen || packs!=null) return;
        if (inspector.modal()) { if (!forward) inspector.nav.back(); return; }
        if (editor!=null || searching || editHud || sheet!=Panel.NONE) return;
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
        modalSpring.snap(0); modalAge=0;
        filtering=false; chapterQuery="";
    }
    private void switchTo(Chapter c) {
        rememberCamera();
        fx.clear();
        fade=chapter==null || reduced?0:1;
        chapter = c; goal = null; dragging = false; selected=jump=focus=null; dim=0;
        if (c == null) return;
        Camera saved = store.getSnapshot().cameras().get(c.id());
        fit = saved == null;
        if (!fit) camera.approach(saved,1);
    }
    private void rememberCamera() {
        if (cameraDirty && chapter!=null && editor==null) store.remember(chapter.id(),camera.position());
        cameraDirty=false;
    }
    void bookClosed() {
        rememberCamera(); dragging=false;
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
        previous=s;
        s = snap;
        if (book!=s.book()) {
            previous=null; fx.clear(); progress.clear(); goal=null;
            inspector.reset();
            book=s.book(); theme=book.theme(); focus=null; navigation=new Navigation();
            if (chapter != null) chapter = book.chapters().stream().filter(c -> c.id().equals(chapter.id())).findFirst().orElse(null);
            if (chapter!=null) navigation.visit(chapter.id(),selected);
        }
        reduced=prefs.reducedMotion; rail=prefs.sidebarPinned;
        var faces=faces();
        if (faces==null) {
            font=bold=display=label=ImGui.getFont(); language="EN";
        } else {
            language=prefs.language(gameLanguage);
            font=faces.body(); bold=faces.bold(); display=faces.heading(); label=faces.label();
        }
        pixel=1/ImGui.getIO().getDisplayFramebufferScaleX();
        if (palette!=theme.presets().get(prefs.themePreset) || edgeOpacity!=prefs.canvasOpacity) {
            palette=theme.presets().get(prefs.themePreset);
            bg = color("canvas_bg"); panel = color("panel_bg"); card = color("panel_elevated");
            line = color("border_subtle"); rim = color("border_strong"); ink = color("text_primary");
            sub = color("text_secondary"); muted = color("text_muted"); brass = color("accent_primary");
            green = color("state_completed"); well=color("slot_bg");
            iconWell=palette.getOrDefault("iconWellBg",well);
            edgeOpacity=prefs.canvasOpacity;
            for (String key:List.of("edge_locked","edge_completed","edge_unlocked","dependencyRequiresColor","dependencyRequiredForColor")) {
                int fallback=key.equals("dependencyRequiresColor")?brass:sub;
                edges.put(key,canvasEdge(palette.getOrDefault(key,fallback),bg,edgeOpacity,rim));
            }
        }
        if (selected!=null && (!s.visible().contains(selected) || chapter==null || !book.quests().get(selected).chapterId().equals(chapter.id()))) selected=jump=null;
        if (sheet==Panel.EMERGENCY && book.emergency().isEmpty()) sheet=Panel.NONE;
        if (sheet==Panel.TEAMS && (!store.active() || s.profile().user().isEmpty())) sheet=Panel.NONE;
        if (chapter == null || !shown(chapter)) {
            switchTo(book.chapters().stream().filter(this::shown).findFirst().orElse(null));
            if (chapter!=null) navigation.visit(chapter.id(),null);
        }
    }

    void drainUpdates() {
        if (!(store instanceof LiveProgressStore live) || !live.pending()) return;
        live.drain();
        if (session==live.generation()) return;
        session=live.generation();
        inspector.reset();
        chapter=null; selected=jump=null; navigation=new Navigation();
        camera.reset(0,0); goal=null; dragging=sidebarDrag=cameraDirty=false;
        editHud=moving=settingsLanguage.open=false;
        searching=filtering=false; chapterQuery=""; railScroll=0;
        queued=context=false; inspectKey=0; KnoxQuestOverlay.discardClicks();
        sheet=Panel.NONE; collectFrame=null; collectQuest=null; chapterOnly=false;
        items=Map.of(); perks=List.of(); editor=null; packs=null;
    }

    private boolean questMoved(RenderSnapshot snap,boolean diagnostics) {
        if (selected==null || s==null || inspector.modal() || sheet!=Panel.NONE) return false;
        if (dev!=diagnostics) return true;
        if (s==snap) return false;
        var q=book.quests().get(selected);
        return q==null || !snap.visible().contains(selected) || s.state(selected)!=snap.state(selected)
                || !s.tasks(q).equals(snap.tasks(q)) || !s.rewards(q).equals(snap.rewards(q));
    }
    void draw(RenderSnapshot snap, float wheel, boolean dev, float ms, int before, int after) {
        if (store instanceof LiveProgressStore live) {
            if ((book!=null && book!=snap.book()) || catalogReady!=live.ready() || questMoved(snap,dev)
                    || sheet==Panel.TEAMS && (wheel!=0 || s==null || !s.profile().equals(snap.profile()))) {
                queued=context=false; inspectKey=0; KnoxQuestOverlay.discardClicks();
            }
            catalogReady=live.ready();
            if (packs!=null && !packs.allowed()) { packs=null; queued=context=false; KnoxQuestOverlay.discardClicks(); }
            if (editor!=null && !editor.allowed()) {
                editor=null; packs=null; fit=true; queued=context=false; inspector.reset(); KnoxQuestOverlay.discardClicks();
            }
            for (var reply=live.editorReply();reply!=null;reply=live.editorReply()) {
                if (inGame && packs!=null && packs.reply(reply)) {
                    queued=context=false; KnoxQuestOverlay.discardClicks();
                } else if (inGame && editor!=null) editor.reply(reply);
            }
            String unmet=live.takeUnmetTask();
            if (selected!=null && unmet!=null && unmet.startsWith(selected+":")) toast(ui("TaskUnmet"));
        }
        var io = ImGui.getIO();
        w = io.getDisplaySizeX(); h = io.getDisplaySizeY(); dt = clampDt(io.getDeltaTime());
        update(snap);
        fx.step(dt,reduced);
        if (!reduced && previous!=null && previous.states()!=s.states() && editor==null && chapter!=null) {
            var nodes=chapter.nodes();
            for (int i=0;i<nodes.size();i++) {
                var n=nodes.get(i); var q=n.quest(); String id=q.id();
                var old=previous.state(id); var now=s.state(id);
                if (old==now || !shown(n)) continue;
                float r=theme.baseNodeSizePx()*.5f*q.scale();
                if (!old.done() && now.done()) fx.spawnCompletionPulseWorld(n.x(),n.y(),r,q.shape(),stateColor(now));
                if (old==LOCKED && now==AVAILABLE) fx.spawnNodeUnlockWorld(id,n.x(),n.y(),r,q.shape(),stateColor(now));
            }
        }
        this.dev = dev; this.wheel = wheel;
        textInput=io.getWantTextInput();
        mx=queued?pressX:ImGui.getMousePosX(); my=queued?pressY:ImGui.getMousePosY(); click=queued && !context; queued=false;
        ease = reduced ? 1 : 1-(float)exp(-dt*17);
        left=rail?RAIL:TAB; right=w-TOOLS; cx=(left+right)/2; cy=h/2;
        boolean expand=rail || filtering || sidebarDrag || (mx>=0 && mx<railWidth+2 && my>=0 && !dragging);
        railWidth=railSpring.step(expand?RAIL:TAB,dt,reduced);
        if (railWidth<TAB+.5f) railWidth=TAB;
        if (railWidth>RAIL-.5f) railWidth=RAIL;
        if (click && mx>=railWidth) filtering=false;
        if (tipLimit>0 && ImGui.getTime()-tipStart>=.14 && abs(ImGui.getIO().getMouseDeltaX())+abs(ImGui.getIO().getMouseDeltaY())<3) {
            tipScroll=clamp(tipScroll-wheel*label.getFontSize()*2,0,tipLimit); this.wheel=0;
        }
        boolean welcoming=prefs.welcomeOpen,inspecting=inspector.modal(),primary=click,secondary=context;
        float pointerX=mx,pointerY=my,scroll=this.wheel;
        var dialog=packs;
        if (welcoming || inspecting || dialog!=null) { mx=my=-10000; click=context=false; this.wheel=0; }
        if (welcoming) inspectKey=0;
        inspector.hover=null;
        ImGui.setNextWindowPos(0,0,ImGuiCond.Always);
        ImGui.setNextWindowSize(w,h,ImGuiCond.Always);
        int flags = ImGuiWindowFlags.NoTitleBar | ImGuiWindowFlags.NoSavedSettings | ImGuiWindowFlags.NoCollapse
                | ImGuiWindowFlags.NoMove | ImGuiWindowFlags.NoResize | ImGuiWindowFlags.NoScrollbar
                | ImGuiWindowFlags.NoScrollWithMouse | ImGuiWindowFlags.NoBackground;
        ImGui.begin("##KnoxFieldAtlas",flags);
        try {
            d = ImGui.getWindowDrawList();
            d.pushClipRect(0,0,w,h,false);
            d.addRectFilled(left,0,right,h,withAlpha(bg,round(prefs.canvasOpacity*255)));
            hint=null;
            if (editor!=null) {
                Book liveBook=book; Chapter liveChapter=chapter;
                try {
                    editor.draw();
                    itemLayer(inspecting,pointerX,pointerY,primary,secondary,scroll);
                }
                finally { book=liveBook; chapter=liveChapter; blocked=context=false; d.popClipRect(); }
                return;
            }
            boolean covered=welcoming || searching || sheet!=Panel.NONE || editHud;
            blocked=covered || selected!=null && (mx>=railWidth || overQuest());
            d.channelsSplit(2);
            d.channelsSetCurrent(1);
            sidebar();
            d.channelsSetCurrent(0);
            blocked=covered || selected!=null || mx<railWidth || mx>=right;
            if (chapter != null) graph();
            else if (prefs.hideVanilla && store.hasPack("vanilla_b42")) {
                d.addRectFilled(left,0,right,h,bg);
                float width=min(right-left-16, max(260,width(bold,ui("ShowVanilla"))+24));
                if (width>0 && button(cx-width/2,cy-20,width,40,ui("ShowVanilla"),true,true)) {
                    prefs.hideVanilla=false;
                    store.packVisibility(prefs.showReplacedPacks,false);
                    if (store.getSnapshot().book().packs().stream().noneMatch(p->p.id().equals("vanilla_b42"))) {
                        prefs.showReplacedPacks=true;
                        store.packVisibility(true,false);
                    }
                    savePrefs();
                }
            } else text(left+30,30,readable(sub,bg),ui("Empty"));
            d.channelsMerge();
            blocked=covered || mx>=right;
            if (selected!=null) modal(book.quests().get(selected));
            String syncWarning=null;
            if (store instanceof LiveProgressStore live) {
                syncWarning=ClientPrefs.notice(inGame,multiplayer,live.active(),live.ready());
            }
            if (syncWarning!=null) warning(syncWarning,8);
            if (fonts.isEmpty()) warning("MissingFont",syncWarning==null?8:41);
            blocked=welcoming || editHud;
            commands();
            if (searching) searchBox();
            else if (sheet!=Panel.NONE) popover();
            blocked=false;
            itemLayer(inspecting,pointerX,pointerY,primary,secondary,scroll);
            if (dev) {
                var index=ItemLookup.current.index();
                box(left+8,h-43, min(870,right-left-16),34,panel,rim);
                text(left+16,h-35,brass,"[DEV] " + (faces()==null?"ASCII":faces().name()) + "   FBO " + before+"/"+after+"   " + round(ms*100)/100f
                        + " ms   " + drawn+"/"+book.quests().size()+"   indexedRecipes: "+(index==null?"-":index.indexedRecipes())
                        +"   skippedRecipes: "+(index==null?"-":index.skippedRecipes()));
            }
            if (!s.errors().isEmpty()) text(16,5,color("warning"),ui("Error")+"  "+s.errors().getFirst());
            if (welcoming) {
                mx=pointerX; my=pointerY; click=primary;
                welcome(scroll);
            }
            d.popClipRect();
        } finally {
            try {
                if (dialog!=null && packs==dialog) {
                    mx=pointerX; my=pointerY; click=primary; this.wheel=scroll; blocked=false;
                    dialog.draw();
                }
                if (toast!=null && ImGui.getTime()<toastUntil) {
                    float span=min(w-24,width(label,toast)+32),x=(w-span)/2;
                    box(x,10,span,38,panel,rim); small(x+16,20,ink,shorten(label,toast,span-32));
                    if (!reduced) QuestFxLayer.renderToastTimerBar(fxDraw.bind(d),x,10,span,38,3.6f-(float)(toastUntil-ImGui.getTime()),3.6f,line,brass,1);
                }
            } finally { context=false; inspectKey=0; ImGui.end(); }
        }
    }

    private void itemLayer(boolean inspecting,float x,float y,boolean primary,boolean secondary,float scroll) {
        if (inspecting) {
            mx=x; my=y; click=primary; context=secondary; wheel=scroll; hint=null;
            inspector.draw();
        }
        if (inspector.hover!=null) hint=inspector.hover.identity();
        if (!Objects.equals(previousTip,hint)) { previousTip=hint; tipStart=ImGui.getTime(); tipScroll=tipLimit=0; }
        if (inspector.hover!=null) inspector.preview(ImGui.getTime()-tipStart>=.14);
        else if (hint!=null && ImGui.getTime()-tipStart>=.14) tooltip(hint);
    }
    private void warning(String key,float y) {
        String text=ui(key);
        float span=min(right-left-16,width(label,text)+28);
        box(cx-span/2,y,span,29,panel,rim);
        small(cx-span/2+14,y+6,key.equals("MainMenuPreview")?sub:brass,shorten(label,text,span-26));
    }
    private int color(String token) { return palette.getOrDefault(token,0xff808080); }
    String tr(String key) { return book.tr(key,language); }
    String ui(String key) { return tr("IGUI_KnoxQuest_"+key); }
    String optional(String key) { return book.optional(key,language); }
    private int stateColor(QuestState state) {
        return switch (state) {
            case LOCKED,EXCLUDED -> color("state_locked"); case AVAILABLE -> color("state_available"); case IN_PROGRESS -> color("state_in_progress");
            case COMPLETE_UNCLAIMED -> color("state_claimable"); case CLAIMED -> green;
        };
    }
    private static float clamp(float x, float lo, float hi) { return max(lo,min(hi,x)); }
    boolean hit(float x,float y,float width,float height) {
        return !blocked && mx>=x && mx<x+width && my>=y && my<y+height;
    }
    boolean pressed(boolean hover) {
        if (!hover || !click) return false;
        click = false; return true;
    }
    float width(ImFont face,String value) { return face.calcTextSizeAX(face.getFontSize(),Float.MAX_VALUE,0,value); }
    float width(String value) { return width(font,value); }
    String shorten(String text,float max) { return shorten(font,text,max); }
    String shorten(ImFont face,String text,float max) {
        if (width(face,text) <= max) return text;
        String suffix=fonts.isEmpty()?"...":"…";
        max-=width(face,suffix);
        if (max<0) return "";
        int lo=0,hi=text.codePointCount(0,text.length());
        while (lo<hi) {
            int mid=(lo+hi+1)>>>1;
            if (width(face,text.substring(0,text.offsetByCodePoints(0,mid)))<=max) lo=mid;
            else hi=mid-1;
        }
        return text.substring(0,text.offsetByCodePoints(0,lo)).stripTrailing()+suffix;
    }
    void write(ImFont face,float x,float y,int col,String value) { d.addText(face,face.getFontSize(),round(x),round(y),col,value); }
    void text(float x,float y,int col,String value) { write(font,x,y,col,value); }
    void small(float x,float y,int col,String value) { write(label,x,y,col,value); }
    private float snap(float v) { return round(v/pixel)*pixel; }
    void rule(float x,float y,float end) { d.addRectFilled(snap(x),snap(y),snap(end),snap(y)+pixel,line); }
    void box(float x,float y,float width,float height,int fill,int stroke) {
        float right=snap(x+width),bottom=snap(y+height);
        x=snap(x); y=snap(y);
        d.addRectFilled(x,y,right,bottom,stroke);
        d.addRectFilled(x+pixel,y+pixel,right-pixel,bottom-pixel,fill);
    }
    boolean button(float x,float y,float width,float height,String value,boolean active,boolean enabled) {
        return button(x,y,width,height,value,active,enabled,false);
    }
    private boolean button(float x,float y,float width,float height,String value,boolean active,boolean enabled,boolean lock) {
        boolean hover = enabled && hit(x,y,width,height), down = hover && ImGui.isMouseDown(0);
        int fill = !enabled ? well : active ? brass : hover ? card : panel;
        box(x,y,width,height,fill,!enabled ? color("edge_locked") : hover ? ink : active ? brass : rim);
        if (!value.isEmpty()) {
            ImFont face=active?bold:font;
            int tint=!enabled?readable(muted,fill):active?bg:ink;
            float center=(snap(x)+snap(x+width))/2,mid=(snap(y)+snap(y+height))/2+(down?pixel:0);
            switch (value) {
                case "×" -> glyph("Close",center,mid,tint);
                case "<", ">" -> glyph(value.equals("<")?"Back":"Forward",center,mid,tint);
                case "+" -> plus(center,mid,tint,true);
                default -> {
                    float space=lock?19:0;
                    String title=shorten(face,value,width-8-space);
                    float start=center-(width(face,title)+space)/2;
                    if (lock) glyph("lock",start+7,mid,tint);
                    write(face,start+space,mid-face.getFontSize()/2,tint,title);
                }
            }
        }
        return pressed(hover);
    }
    void bar(float x,float y,float width,float fraction,int tint) {
        d.addRectFilled(x,y,x+width,y+2,line);
        if (fraction > 0) d.addRectFilled(x,y,x+width*min(fraction,1),y+2,tint);
    }
    private float smooth(Object key,float fraction) {
        var spring=progress.get(key);
        if (spring==null) progress.put(key,spring=new Spring1D(fraction,OMEGA_PROGRESS));
        return spring.step(fraction,dt,reduced);
    }
    void icon(String item,float x,float y,float size,int alpha) {
        var tex = textures.get(item);
        float r = size/2;
        if (tex != null) {
            var rect=ItemInspection.icon(snap(2*x)/2-r,snap(2*y)/2-r,size,size,tex.aspect);
            d.addImage(tex.texId,rect.x(),rect.y(),rect.x()+rect.width(),rect.y()+rect.height(),tex.u0,tex.v0,tex.u1,tex.v1,withAlpha(-1,alpha));
        } else small(x-width(label,"?")/2,y-label.getFontSize()/2,withAlpha(sub,alpha),"?");
    }
    private void commands() {
        d.addRectFilled(right,0,w,h,panel);
        d.addRectFilled(right,0,right+pixel,h,rim);
        int ready=s.claimable();
        if (tool(right,4,TOOLS,"ClaimAll",ready>0 || sheet==Panel.COLLECT,store.active())) {
            toggle(Panel.COLLECT); collectScroll=collectLimit=0;
        }
        if (ready>0) {
            String count=Integer.toString(ready);
            small((float)floor((snap(right)+snap(w)-width(label,count))/2),34,brass,count);
        }
        if (tool(right,54,TOOLS,"SmartPin",sheet==Panel.PINS,chapter!=null)) toggle(Panel.PINS);
        if (tool(right,94,TOOLS,"Search",searching,true)) { if (searching) closeSearch(); else find(); }
        if (tool(right,134,TOOLS,"Teams",sheet==Panel.TEAMS || !s.profile().invites().isEmpty(),store.active() && !s.profile().user().isEmpty())) {
            toggle(Panel.TEAMS); teamEntry=""; teamScroll=0; confirmDisband=0;
            if (sheet==Panel.TEAMS) store.action("team_online","");
        }
        if (tool(right,174,TOOLS,"Filter",sheet==Panel.FILTER || s.filter()!=Filter.ALL,true)) toggle(Panel.FILTER);
        if (tool(right,214,TOOLS,"Guide",sheet==Panel.GUIDE,true)) toggle(Panel.GUIDE);
        float bottom=h-42;
        if (tool(right,bottom,TOOLS,"Close",false,true)) KnoxQuestOverlay.setOpen(false);
        if (store instanceof LiveProgressStore live && mayEdit(live) && tool(right,bottom-=40,TOOLS,"Edit",false,true)) {
            if (searching) closeSearch();
            rememberCamera();
            sheet=Panel.NONE; selected=jump=focus=null; filtering=dragging=false; goal=null; dim=0;
            if (chapter==null) packs=new PackDialog(this,live,false);
            else editor=new AtlasEditor(this,live);
        }
        if (tool(right,bottom-=40,TOOLS,"Settings",sheet==Panel.SETTINGS,true)) toggle(Panel.SETTINGS);
        if (!book.emergency().isEmpty() && tool(right,bottom-40,TOOLS,"Emergency",sheet==Panel.EMERGENCY,true)) toggle(Panel.EMERGENCY);
        if (ImGui.getTime()<pinFeedback) hint=ui("Pinned")+"   "+s.pinnedQuestIds().size();
    }
    private void toggle(Panel p) {
        settingsLanguage.open=false;
        if (searching) closeSearch();
        sheet=sheet==p?Panel.NONE:p;
        sheetScroll=0;
        filtering=false;
    }
    boolean tool(float x,float y,float size,String name,boolean active,boolean enabled) {
        boolean hover=hit(x,y,size,size);
        float left=snap(x),right=snap(x+size),top=snap(y),bottom=snap(y+size);
        if (hover && enabled) d.addRectFilled(left+pixel,top,right-pixel,bottom,card);
        glyph(name,(left+right)/2,(top+bottom)/2,!enabled?muted:active?brass:ink);
        if (hover) hint=ui(name)+(name.equals("Search")?"   Ctrl+F":name.equals("Back")?"   Backspace":name.equals("Close")?"   "+prefs.toggleKey:"");
        return enabled && pressed(hover);
    }
    void glyph(String name,float x,float y,int c) {
        glyph(name,x,y,c,20);
    }
    private void glyph(String name,float x,float y,int c,float size) {
        var glyph=IconGlyphs.fromToolName(name);
        if (glyph!=null) IconGlyphs.draw(fxDraw.bind(d),glyph,snap(x*2)/2,snap(y*2)/2,size,c,pixel);
    }
    private void sidebar() {
        if (railWidth==TAB) {
            d.addRectFilled(0,0,TAB,h,panel); d.addLine(TAB,0,TAB,h,rim);
            glyph("Forward",9,cy,sub); return;
        }
        float x=railWidth-RAIL;
        d.addRectFilled(x,0,railWidth,h,panel); d.addLine(railWidth-1,0,railWidth-1,h,line);
        if (!book.groups().isEmpty()) icon(book.groups().getFirst().icon(),x+23,25,25,255);
        boolean history=navigation.canBack() || navigation.canForward();
        ImFont titleFace=history && width(display,ui("Title"))>118?bold:display;
        write(titleFace,x+43,25-titleFace.getFontSize()/2,ink,ui("Title"));
        if (history) {
            if (tool(x+161,11,28,"Back",false,navigation.canBack())) history(false);
            if (tool(x+189,11,28,"Forward",false,navigation.canForward())) history(true);
        }
        if (tool(x+217,9,32,"Sidebar",rail,true)) { prefs.sidebarPinned=!rail; savePrefs(); }
        rule(x,49,railWidth);
        if (book.chapters().isEmpty()) return;
        boolean many=book.chapters().size()>8;
        float top=many?98:50,bottom=h-64;
        float density=clamp((bottom-top)/max(1,book.groups().size()*51+book.chapters().size()*50),.65f,1);
        float headerHeight=round(42*density),rowHeight=round(50*density),gap=(float)floor(9*density);
        if (many) {
            box(x+10,59,RAIL-20,30,bg,filtering?brass:rim); glyph("Search",x+27,74,muted);
            small(x+44,67,filtering?ink:sub,chapterQuery.isEmpty()&&!filtering?ui("FindChapter"):shorten(label,chapterQuery,RAIL-91)+(filtering?"|":""));
            if (!chapterQuery.isEmpty()) glyph("Close",railWidth-25,74,muted);
            if (pressed(hit(x+10,59,RAIL-20,30))) {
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
                if (!shown(c) || !query.isEmpty() && !tr(c.titleKey()).toLowerCase(Locale.ROOT).contains(query)) continue;
                if (!header) {
                    boolean hover=inside && hit(x,y,RAIL,headerHeight);
                    d.addRectFilled(x,y,railWidth-1,y+headerHeight,hover?card:bg);
                    if (pressed(hover) && query.isEmpty()) {
                        if (!prefs.collapsedGroups.remove(group.id())) prefs.collapsedGroups.add(group.id());
                        savePrefs(); closed=!closed;
                    }
                    float arrow=railWidth-22,mid=y+headerHeight/2;
                    if (closed) d.addTriangleFilled(arrow-4,mid-6,arrow+4,mid,arrow-4,mid+6,muted);
                    else d.addTriangleFilled(arrow-6,mid-4,arrow+6,mid-4,arrow,mid+4,muted);
                    String title=tr(group.titleKey());
                    ImFont groupFace=headerHeight<35 || width(display,title)>RAIL-51?bold:display;
                    write(groupFace,x+14,mid-groupFace.getFontSize()/2,ink,shorten(groupFace,title,RAIL-51));
                    if (hover && width(groupFace,title)>RAIL-51) hint=title;
                    y+=headerHeight; header=true;
                }
                if (closed) continue;
                boolean hover=inside && hit(x,y,RAIL,rowHeight);
                if (pressed(hover)) visit(c,null);
                boolean active=chapter==c;
                if (y+rowHeight>top && y<bottom) {
                    float mid=y+rowHeight/2;
                    if (active || hover) d.addRectFilled(x,y,railWidth-1,y+rowHeight,card);
                    rule(x,y+rowHeight-pixel,railWidth-1);
                    String ratio=count.done()+"/"+count.total(),title=tr(c.titleKey());
                    float tx=railWidth-13-width(label,ratio),space=tx-x-49;
                    ImFont face=active?bold:font;
                    icon(c.icon(),x+23,mid,20,255);
                    if (count.ready()>0) { glyph("ClaimAll",tx-15,mid,brass); space-=22; }
                    if (width(face,title)>space) face=label;
                    write(face,x+42,mid-face.getFontSize()/2,active?brass:ink,shorten(face,title,space));
                    small(tx,mid-label.getFontSize()/2,active || count.ready()>0?brass:muted,ratio);
                    if (hover && (count.ready()>0 || width(face,title)>space)) hint=title+(count.ready()>0?"\n"+ui("READY")+": "+count.ready():"");
                }
                y+=rowHeight;
            }
            if (header) y+=gap;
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
        write(bold,railWidth-16-width(bold,ratio),bottom+14,ink,ratio); bar(x+16,bottom+42,RAIL-32,smooth(pack,fraction),green);
    }
    void scrollbar(float x,float y,float height,float pos,float limit) {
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
        float x=w/2-285,y=49,height=95+max(1,rows)*44;
        d.addRectFilled(0,0,w,h,withAlpha(bg,148)); surface(x,y,570,height);
        glyph("Search",x+28,y+27,brass); text(x+51,y+19,ink,s.query().isEmpty()?ui("SearchHint"):shorten(s.query(),425)+"|");
        small(x+514,y+20,sub,Integer.toString(s.results().size())); d.addLine(x,y+53,x+570,y+53,line);
        searchOffset=(int)clamp(searchOffset-wheel,0,s.results().size()-rows);
        if (pressed(my>=0 && !hit(x,y,570,height))) { closeSearch(); return; }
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
        float width=816,x=right-width-10,y=10,height=466;
        if (sheet==Panel.SETTINGS) {
            width=min(width,right-20); height=min(478,h-24); x=right-width-10; y=h-height-12;
        }
        int rows=max(1,min(6,(int)((h-y-112)/64)));
        if (sheet==Panel.FILTER) { width=216; x=right-width-8; y=172; height=214; }
        if (sheet==Panel.PINS) { width=370; x=right-width-8; y=52; height=147; }
        if (sheet==Panel.GUIDE) { width=min(680,w-24); height=min(538,h-24); x=(w-width)/2; y=(h-height)/2; d.addRectFilled(0,0,right,h,withAlpha(bg,155)); }
        if (sheet==Panel.COLLECT) { width=min(710,right-30); height=min(640,h-36); x=(w-width)/2; y=(h-height)/2; d.addRectFilled(0,0,right,h,withAlpha(bg,155)); }
        if (sheet==Panel.EMERGENCY) { width=460; x=right-width-8; height=106+min(book.emergency().size(),rows)*64; y=h-height-12; }
        if (sheet==Panel.TEAMS) { width=min(556,w-24); height=min(488,h-24); x=(w-width)/2; y=(h-height)/2; d.addRectFilled(0,0,w,h,withAlpha(bg,155)); }
        if (pressed(my>=0 && !hit(x,y,width,height))) { settingsLanguage.open=false; sheet=Panel.NONE; return; }
        if ((sheet==Panel.GUIDE || sheet==Panel.SETTINGS) && (width<300 || height<90)) return;
        surface(x,y,width,height);
        heading(x+18,y+15,ui(switch(sheet){case SETTINGS->"Settings";case GUIDE->"Guide";case FILTER->"Filter";case TEAMS->"Teams";
            case PINS->"PinnedHud"; case COLLECT->"ClaimAll";default->"Emergency";}));
        if (button(x+width-43,y+10,30,29,"×",false,true)) { settingsLanguage.open=false; sheet=Panel.NONE; return; }
        if ((sheet==Panel.GUIDE || sheet==Panel.SETTINGS) && !settingsLanguage.open
                && width>=520 && button(x+width-270,y+10,218,30,ui("ShowWelcome"),false,true)) {
            sheet=Panel.NONE; welcomeScroll=welcomeLimit=0; prefs.openWelcome(true); KnoxQuestOverlay.discardClicks(); return;
        }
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
            case COLLECT -> collect(x,y,width,height-70);
            case PINS -> {
                if (button(x,y,width,34,ui("SmartPin"),false,chapter!=null)) {
                    store.smartPin(chapter,prefs.autoPinLimit); pinFeedback=ImGui.getTime()+1.6; sheet=Panel.NONE;
                }
                if (button(x,y+42,width,34,ui("PinnedHud")+":  "+ui(prefs.hudVisible()?"On":"Off"),false,true)) {
                    prefs.pinnedHudMode=prefs.hudVisible()?"hidden":"full"; savePrefs();
                }
            }
            case SETTINGS, GUIDE -> {
                boolean settings=sheet==Panel.SETTINGS;
                float view=height-62, limit=max(0,(settings?416:canSubmit() && !store.previewOnly()?455:480)-view);
                boolean inside=hit(x,y,width,view), wasBlocked=blocked;
                sheetScroll=clamp(sheetScroll-(inside && !settingsLanguage.open?wheel*42:0),0,limit);
                blocked=wasBlocked || !inside && !settingsLanguage.open;
                d.pushClipRect(x-1,y,x+width+2,y+view,true);
                if (settings) settings(x,y-sheetScroll,width);
                else guide(x,y-sheetScroll,width);
                d.popClipRect(); blocked=wasBlocked;
                scrollbar(x+width+4,y,view,sheetScroll,limit);
            }
            case TEAMS -> teams(x,y,width,height-70);
            case EMERGENCY -> {
                boolean live=canSubmit() && !s.profile().user().isEmpty();
                var items=book.emergency(); int previousOffset=emergencyOffset;
                emergencyOffset=(int)clamp(emergencyOffset-wheel,0,max(0,items.size()-rows));
                if (!Navigation.canTake(live,wheel,previousOffset,emergencyOffset)) {
                    click=context=false; KnoxQuestOverlay.discardClicks();
                }
                scrollbar(x+width+6,y,rows*64,emergencyOffset*64,(items.size()-rows)*64);
                for (int i=emergencyOffset;i<min(items.size(),emergencyOffset+rows);i++) {
                    var item=items.get(i);
                    var key=item.packId()+":"+item.id();
                    int remaining=s.remaining("e:"+key,System.nanoTime());
                    box(x+2,y+7,42,42,iconWell,rim); icon(item.item(),x+23,y+28,32,255);
                    String label=tr(item.labelKey())+(item.count()>1?"  ×"+item.count():"");
                    write(bold,x+54,y+9,ink,shorten(bold,label,width-201));
                    if (hit(x,y,width-140,57)) hint=label;
                    if (hit(x+2,y+7,42,42)) inspector.slot(item.item(),item.count(),"","","",false);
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
    private void collect(float x,float top,float width,float height) {
        float bottom=top+height-60,end=x+width;
        int cols=max(1,(int)((width-30)/60));
        // A server reply or reload may have moved a different payout under a queued press.
        if (wheel!=0 || collectFrame==null || collectFrame.book()!=book
                || !collectFrame.claimedRewards().equals(s.claimedRewards()) || !collectFrame.states().equals(s.states())
                || !collectFrame.progress().equals(s.progress()) || !collectFrame.choices().equals(s.choices())
                || !collectFrame.visible().equals(s.visible()) || !collectFrame.profile().equals(s.profile())) {
            click=context=false;
            KnoxQuestOverlay.discardClicks();
        }
        if (chapter==null) chapterOnly=false;
        boolean local=option(x,top,186,ui("CurrentChapter"),chapterOnly);
        boolean all=option(x+192,top,160,ui("AllChapters"),!chapterOnly);
        if ((local && chapter!=null && !chapterOnly) || (all && chapterOnly)) {
            chapterOnly=local; collectScroll=collectLimit=0; collectQuest=null;
            KnoxQuestOverlay.discardClicks();
        }
        top+=41;
        boolean inside=hit(x,top,width,bottom-top),safe=false;
        if (collectQuest!=null) {
            if (reduced || wheel!=0 || collectFrame==null || collectFrame.book()!=book) collectQuest=null;
            else if (s.claimed(collectQuest,collectReward)) {
                fx.spawnClaimFlash(collectX,collectY,52,52,brass); collectQuest=null;
            }
        }
        collectFrame=s;
        if (inside) collectScroll=clamp(collectScroll-wheel*54,0,collectLimit);
        blocked=!inside;
        d.pushClipRect(x,top,end,bottom,true);
        float start=top-collectScroll,y=start;
        for (var c:book.chapters()) {
            if (chapterOnly && c!=chapter) continue;
            if (s.counts().get(c.id()).ready()==0) continue;
            boolean header=false;
            for (var n:c.nodes()) {
                var q=n.quest();
                if (n.link() || !s.visible().contains(q.id()) || s.state(q.id())!=COMPLETE_UNCLAIMED) continue;
                if (!header) {
                    d.addRectFilled(x,y,end,y+37,card);
                    write(bold,x+12,y+9,ink,shorten(bold,tr(c.titleKey()),width-24));
                    y+=41; header=true;
                }
                write(bold,x+12,y+7,ink,shorten(bold,tr(q.titleKey()),width-24)); y+=32;
                for (var r:s.rewards(q)) if (!s.claimed(q,r)) {
                    boolean choice=r.type()==RewardType.CHOICE;
                    int selected=s.choice(q,r);
                    safe|=!choice;
                    if (choice) {
                        var entries=book.tables().get(r.tableId()).entries();
                        for (int i=0;i<entries.size();i++) {
                            float px=x+20+i%cols*60,py=y+i/cols*60;
                            if (py+52<top || py>bottom) continue;
                            tile(px,py,q,entries.get(i),selected==i,r);
                            if (pressed(hit(px,py,52,52))) intents.choose(q.id(),r.id(),i);
                        }
                        y+=60*((entries.size()+cols-1)/cols);
                    }
                    if (y+50>=top && y<bottom) {
                        var entry=choice && selected>=0?book.tables().get(r.tableId()).entries().get(selected):r;
                        if (!choice) tile(x+20,y,q,r,false,null);
                        String name=itemName(entry);
                        float tx=x+(choice?20:86);
                        text(tx,y+(choice?8:16),sub,shorten(name,end-152-tx));
                        if (hit(tx,y,end-152-tx,34)) hint=name+(r.teamReward()?"\n"+ui("TeamReward"):"");
                        float takeY=y+(choice?0:9);
                        boolean enabled=canSubmit() && (!choice || selected>=0);
                        if (!enabled && hit(end-135,takeY,124,34)) hint=ui(canSubmit()?"ClaimChoose":"EditorSync");
                        if (button(end-135,takeY,124,34,ui("Take"),false,enabled)) {
                            if (!reduced) {
                                collectQuest=q; collectReward=r;
                                collectX=x+20+(choice?selected%cols*60:0);
                                collectY=y-(choice?((book.tables().get(r.tableId()).entries().size()-1)/cols+1-selected/cols)*60:0);
                            }
                            store.claimReward(q.id(),r.id());
                        }
                    }
                    y+=choice?43:60;
                }
                rule(x,y,end); y+=6;
            }
        }
        fx.renderScreen(fxDraw.bind(d));
        d.popClipRect(); blocked=false;
        collectLimit=max(0,y+collectScroll-bottom);
        if (collectScroll>collectLimit) { collectScroll=collectLimit; collectFrame=null; }
        scrollbar(end+6,top,bottom-top,collectScroll,collectLimit);
        if (y==start) text(x+12,top+16,sub,ui("EmptyRewards"));
        rule(x,bottom+4,end);
        small(x,bottom+24,sub,shorten(label,ui("CollectTip"),width-246));
        if (button(end-236,bottom+17,236,40,ui(chapterOnly?"SafeChapter":"Safe"),true,canSubmit() && safe))
            store.claimAll(chapterOnly?chapter:null);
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
                if (button(x,y,236,32,ui("InviteSafehouse"),false,multiplayer)) store.action("team_invite_safehouse","");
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
        if (leader && !profile.onlinePlayers().isEmpty()) rows+=1+profile.onlinePlayers().size();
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
        if (leader && !profile.onlinePlayers().isEmpty()) {
            section(x,y+8,ui("OnlinePlayers"),width); y+=36;
            for (String name:profile.onlinePlayers()) {
                if (button(x,y,width,31,ui("Invite")+"   "+name,false,true)) store.action("team_invite",name);
                if (hit(x,y,width,31)) hint=name;
                y+=36;
            }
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
            String title=i<0?"":profile.titles().get(i), label=i<0?ui("NoTitle"):book.title(title,language);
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
        if (selected) status(CLAIMED,x+12,y+16,brass);
        ImFont face=selected?bold:font;
        if (width(face,value)>width-28) face=label;
        write(face,x+24,y+7,selected?brass:ink,shorten(face,value,width-28));
        return pressed(hover);
    }
    private boolean setting(float x,float y,float column,String key,String value) {
        String title=ui(key);
        float control=min(174,round(column*.48f)), titleWidth=column-control-5;
        small(x,y+8,sub,shorten(label,title,titleWidth));
        if (hit(x,y,titleWidth,31) && width(label,title)>titleWidth) hint=title;
        return button(x+column-control,y,control,31,value,false,true);
    }
    final class LanguageMenu {
        boolean open;
        private int offset;
        private String title(String code) { return code.equals("AUTO")?ui("AutoLanguage").replace("{code}",gameLanguage):code; }
        String draw(float x,float y,float width,String current,List<String> codes) {
            if (button(x,y,width,31,"",false,!fonts.isEmpty())) {
                open=!open; offset=0;
            }
            small(x+10,y+8,fonts.isEmpty()?muted:ink,shorten(label,title(current),width-34));
            float cx=x+width-14,cy=y+16;
            d.addTriangleFilled(cx-4,cy-2,cx+4,cy-2,cx,cy+3,sub);
            if (!open) return current;
            int rows=min(6,codes.size());
            float height=rows*30+6,top=y+34+height<h?y+34:y-height-3;
            offset=Math.clamp(offset-round(wheel),0,codes.size()-rows); wheel=0;
            ImDrawList saved=d; d=ImGui.getForegroundDrawList();
            try {
                box(x,top,width,height,panel,rim);
                for (int i=0;i<rows;i++) {
                    float row=top+3+i*30;
                    String code=codes.get(offset+i);
                    boolean hover=hit(x,row,width,30);
                    if (hover) d.addRectFilled(x+2,row,x+width-2,row+30,card);
                    small(x+10,row+7,code.equals(current)?brass:ink,shorten(label,title(code),width-21));
                    if (pressed(hover)) { open=false; return code; }
                }
                if (codes.size()>rows) scrollbar(x+width-7,top+4,height-8,offset*30,(codes.size()-rows)*30);
                if (pressed(true)) open=false;
                return current;
            } finally { d=saved; }
        }
    }
    private boolean checkbox(float x,float y,String key,boolean checked) {
        boolean hover=hit(x,y,375,24);
        box(x,y+3,19,19,well,hover?ink:rim);
        if (checked) status(CLAIMED,x+10,y+12,brass);
        small(x+28,y+4,ink,ui(key));
        return pressed(hover);
    }
    private void settings(float x,float y,float width) {
        boolean clicked=click;
        float column=min(375,(width-24)/2), col=x+width-column, control=min(174,round(column*.48f));
        var codes=new ArrayList<>(book.strings().keySet());
        if (!codes.contains(prefs.lang)) codes.add(prefs.lang);
        codes.remove("AUTO"); Collections.sort(codes); codes.addFirst("AUTO");
        small(x,y+213,sub,ui("Language"));
        String languageCode=settingsLanguage.draw(x+column-control,y+205,control,prefs.lang,codes);
        if (!prefs.lang.equals(languageCode)) { prefs.lang=languageCode; KnoxQuestOverlay.invalidateLabels(); }
        for (int i=0;i<ClientPrefs.THEMES.size();i++) {
            String name=ClientPrefs.THEMES.get(i);
            float cell=(width+2)/4;
            if (option(x+i*cell,y,cell-2,ui(name),name.equals(prefs.themePreset)) && !name.equals(prefs.themePreset)) {
                prefs.themePreset=name;
                prefs.edgeStyle=name.equals(theme.themePreset())?theme.edgeStyle():ClientPrefs.defaultEdge(name);
            }
        }
        rule(x,y+42,x+width); y+=15;
        if (setting(x,y+38,column,"Scale",round(100*scale())+"%")) { prefs.uiScale=next(ClientPrefs.SCALES,scale()); fit=true; }
        if (setting(x,y+76,column,"Labels",ui(prefs.showLabelsMode))) prefs.showLabelsMode=next(ClientPrefs.LABELS,prefs.showLabelsMode);
        if (setting(x,y+114,column,"Edges",ui(prefs.edgeStyle))) prefs.edgeStyle=next(ClientPrefs.EDGES,prefs.edgeStyle);
        if (setting(x,y+152,column,"Motion",ui(reduced?"On":"Off"))) prefs.reducedMotion=!reduced;
        if (setting(x,y+228,column,"Opacity",round(prefs.canvasOpacity*100)+"%")) prefs.canvasOpacity=next(List.of(1f,.86f,.75f,.65f),prefs.canvasOpacity);
        if (setting(x,y+266,column,"Pattern",ui(prefs.canvasPattern))) prefs.canvasPattern=next(ClientPrefs.PATTERNS,prefs.canvasPattern);
        if (setting(col,y+38,column,"PinnedHud",ui(prefs.pinnedHudMode))) prefs.pinnedHudMode=next(ClientPrefs.HUD_MODES,prefs.pinnedHudMode);
        if (setting(col,y+76,column,"HudScale",round(100*prefs.pinnedHudScale)+"%")) prefs.pinnedHudScale=next(List.of(.75f,1f,1.15f,1.25f,1.4f),prefs.pinnedHudScale);
        String style=!multiplayer && prefs.notificationStyle.equals("chat")?"ChatSolo":prefs.notificationStyle;
        if (setting(col,y+114,column,"Notifications",ui(style))) prefs.notificationStyle=next(ClientPrefs.NOTIFICATIONS,prefs.notificationStyle);
        if (setting(col,y+152,column,"Pause",ui(prefs.pauseInSingleplayer?"On":"Off"))) prefs.pauseInSingleplayer=!prefs.pauseInSingleplayer;
        if (setting(col,y+190,column,"SuppressAuto",ui(prefs.suppressAllAutoclaim?"On":"Off"))) {
            prefs.suppressAllAutoclaim=!prefs.suppressAllAutoclaim;
            store.action("suppress_autoclaim",Boolean.toString(prefs.suppressAllAutoclaim));
        }
        if (setting(x,y+304,column,"ToggleKey",prefs.toggleKey)) prefs.toggleKey=next(ClientPrefs.TOGGLE_KEYS,prefs.toggleKey);
        if (store.multiplePacks() && setting(col,y+304,column,"ShowReplaced",ui(prefs.showReplacedPacks?"On":"Off")))
            prefs.showReplacedPacks=!prefs.showReplacedPacks;
        if (checkbox(x,y+352,"AllowInMainMenu",prefs.allowInMainMenu)) prefs.allowInMainMenu=!prefs.allowInMainMenu;
        if (checkbox(x,y+378,"HideVanilla",prefs.hideVanilla)) prefs.hideVanilla=!prefs.hideVanilla;
        if (clicked && !click) {
            store.packVisibility(prefs.showReplacedPacks,prefs.hideVanilla);
            savePrefs();
        }
        if (button(col,y+228,column,31,ui("MoveHUD"),false,prefs.hudVisible() && !s.pinnedQuestIds().isEmpty())) {
            sheet=Panel.NONE; editHud=true;
        }
        if (button(col,y+266,column,31,ui("Reload")+"  Ctrl+R",false,true)) KnoxQuestOverlay.reload();
        rule(x,y+348,x+width);
        if (store instanceof LiveProgressStore live) {
            float half=(column-8)/2;
            if (button(col,y+361,half,32,ui("EditorPacks"),false,mayEdit(live))) {
                sheet=Panel.NONE; packs=new PackDialog(this,live,false);
            }
            if (button(col+half+8,y+361,half,32,ui("EditorTransfer"),false,mayEdit(live))) {
                sheet=Panel.NONE; packs=new PackDialog(this,live,false); packs.transfer();
            }
        }
    }
    void editPack(LiveProgressStore live,String id) throws IOException {
        if (!mayEdit(live)) throw new IOException(ui("EditorConflict"));
        update(live.getSnapshot());
        var groups=new HashSet<String>();
        for (var g:book.groups()) if (id.equals(g.packId())) groups.add(g.id());
        var first=book.chapters().stream().filter(c->groups.contains(c.groupId())).findFirst().orElseThrow(()->new IOException(ui("EditorHidden")));
        packs=null; sheet=Panel.NONE;
        if (chapter==null || !groups.contains(chapter.groupId())) switchTo(first);
        else rememberCamera();
        editor=new AtlasEditor(this,live,id,null);
    }
    private void welcome(float scroll) {
        float width=min(920,w-24),height=min(542,h-24),x=round((w-width)/2),y=round((h-height)/2);
        if (width<190 || height<160) return;
        d.addRectFilled(0,0,w,h,withAlpha(bg,192));
        surface(x,y,width,height);
        float introY=y+46, wrap=width-48, footer=y+height-76;
        heading(x+24,y+15,shorten(display,ui("Welcome"),wrap));
        String intro=ui("WelcomeIntro");
        d.addText(font,font.getFontSize(),x+24,introY,sub,intro,wrap);
        float top=min(footer-1,max(y+88,introY+font.calcTextSizeAY(font.getFontSize(),Float.MAX_VALUE,wrap,intro)+16));
        rule(x+24,top-8,x+width-24);
        if (hit(x,top,width,footer-top)) welcomeScroll=clamp(welcomeScroll-scroll*45,0,welcomeLimit);
        d.pushClipRect(x+24,top,x+width-24,footer,true);
        float row=top-welcomeScroll;
        row=welcomeRow(x,row,width,"compass","WelcomeNavigation");
        row=welcomeRow(x,row,width,"gift","WelcomeQuests");
        row=welcomeRow(x,row,width,"recipeBook","WelcomeItems");
        row=welcomeRow(x,row,width,"teams","WelcomeTeams");
        row=welcomeRow(x,row,width,"pencil","WelcomeEditor");
        d.popClipRect();
        welcomeLimit=max(0,row+welcomeScroll-2-footer); welcomeScroll=min(welcomeScroll,welcomeLimit);
        scrollbar(x+width-15,top,footer-top,welcomeScroll,welcomeLimit);
        rule(x+24,footer,x+width-24);
        float buttonWidth=min(262,wrap);
        if (wrap-buttonWidth>=260)
            d.addText(label,label.getFontSize(),x+24,footer+21,sub,ui("WelcomeSettings"),wrap-buttonWidth-16);
        if (button(x+width-24-buttonWidth,footer+18,buttonWidth,40,ui("WelcomeOpen"),true,true)) escape();
    }
    private float welcomeRow(float x,float y,float width,String icon,String key) {
        float wrap=width-100, size=font.getFontSize();
        glyph(icon,x+38,y+31,brass,28);
        write(bold,x+70,y,ink,shorten(bold,ui(key),wrap));
        String value=prefs.withToggleKey(ui(key+"Text"));
        d.addText(font,size,x+70,y+23,sub,value,wrap);
        return y+max(76,31+font.calcTextSizeAY(size,Float.MAX_VALUE,wrap,value));
    }
    private void guide(float x,float y,float width) {
        int i=0;
        for (var state:QuestState.values()) {
            float v=y+17+33*i++;
            status(state,x+14,v,stateColor(state));
            text(x+37,v-font.getFontSize()/2,sub,ui(state.name()));
        }
        String help=prefs.withToggleKey(ui("Help")).replace("{fit}",prefs.toggleKey.equals("Home")?"":"Home / ");
        d.addText(font,font.getFontSize(),x+204,y+6,ink,help,width-210);
        d.addText(font,font.getFontSize(),x,y+205,sub,ui("Shapes"),width);
        rule(x,y+254,x+width); y+=269;
        for(String key:List.of("GuideTasks","GuideRewards","GuideTeams")) {
            write(bold,x,y,ink,ui(key)); d.addText(font,font.getFontSize(),x+122,y,sub,ui(key+"Text"),width-122); y+=65;
        }
        if (!store.active() || store.previewOnly()) small(x,y,muted,ui("Preview"));
    }

    void loadPrefs(Path file) {
        prefsFile=file;
        var b=store.getSnapshot().book();
        prefs.themePreset=b.theme().themePreset(); prefs.edgeStyle=b.theme().edgeStyle();
        prefs.reducedMotion=b.theme().reducedMotionDefault();
        for (var g:b.groups()) if (g.defaultCollapsed()) prefs.collapsedGroups.add(g.id());
        prefs=ClientPrefs.load(file,prefs);
        prefs.openWelcome(false);
        store.packVisibility(prefs.showReplacedPacks,prefs.hideVanilla);
        KnoxQuestOverlay.pauseBook=prefs.pauseInSingleplayer;
        railWidth=prefs.sidebarPinned?RAIL:TAB;
        railSpring.snap(railWidth);
    }
    private void savePrefs() {
        KnoxQuestOverlay.pauseBook=prefs.pauseInSingleplayer;
        try { if (prefsFile!=null) prefs.save(prefsFile); }
        catch (IOException | RuntimeException ex) { System.err.println("[KnoxQuest] Cannot save client settings: "+ex); }
    }
    boolean hasOverlay(RenderSnapshot snap) {
        if (snap==null || !canOpen()) return false;
        if (prefs.hudVisible() && !snap.pinnedQuestIds().isEmpty()) return true;
        return !snap.toasts().isEmpty() && System.nanoTime()-snap.toasts().getLast().started()<3_600_000_000L;
    }
    void overlay(RenderSnapshot snap, boolean interactive) {
        if (!hasOverlay(snap)) return;
        String notifications=prefs.notifications(multiplayer);
        if (interactive && prefs.welcomeOpen && !notifications.equals("chat")) return;
        if (!interactive || s!=snap) update(snap);
        d=ImGui.getForegroundDrawList();
        w=ImGui.getIO().getDisplaySizeX(); h=ImGui.getIO().getDisplaySizeY();
        if (!interactive) { editHud=moving=false; dt=clampDt(ImGui.getIO().getDeltaTime()); fx.clear(); }
        if (prefs.hudVisible() && !s.pinnedQuestIds().isEmpty() && (!interactive || editHud)) pinnedHud(interactive);
        boolean covered=interactive && (editor!=null || searching || sheet!=Panel.NONE || editHud || selected!=null);
        long now=System.nanoTime(); float y=interactive ? 10 : 24;
        for (var t:s.toasts()) {
            float age=(now-t.started())/1e9f;
            if (age>=3.6f) continue;
            if (!t.delivered().isEmpty() || !t.inviter().isEmpty()) {
                if (!notifications.equals("off")) y+=receipt(t,y,age,notifications.equals("chat"));
                continue;
            }
            var q=t.chapter()?null:book.quests().get(t.questId());
            String title=t.chapter()?chapterTitle(t.questId()):tr(q.titleKey());
            boolean ready=t.optional()?s.bonusReady(t):t.ready() && s.state(t.questId())==COMPLETE_UNCLAIMED;
            String status=ui(t.chapter()?"ChapterDone":ready?"COMPLETE_UNCLAIMED":"Completed");
            if (t.optional()) status=ui(ready?"TeamBonusReady":"TeamOptional");
            else if (t.team() && !t.chapter()) status=ui(ready?"TeamReady":"TeamCompleted");
            if (t.started()>lastNotification && notifications.equals("chat")) store.action("local_chat",status+": "+title);
            lastNotification=max(lastNotification,t.started());
            if (covered && !t.team() || !notifications.equals("toast")) continue;
            float fade=QuestFxLayer.toastAlpha(age,3.6f,reduced);
            int a=round(255*fade); float x=w/2-172, top=y+QuestFxLayer.toastOffsetY(age,3.6f,reduced);
            int tint=withAlpha(ready ? brass:green,a);
            box(x,top,344,56,withAlpha(panel,a),withAlpha(rim,a));
            if (!reduced) QuestFxLayer.renderToastTimerBar(fxDraw.bind(d),x,top,344,56,age,3.6f,line,ready?brass:green,fade);
            status(ready?COMPLETE_UNCLAIMED:CLAIMED,x+63,top+16,tint);
            if (q!=null) icon(q.icon(),x+29,top+28,31,a);
            else for (var c:book.chapters()) if (c.id().equals(t.questId())) icon(c.icon(),x+29,top+28,31,a);
            small(x+81,top+9,tint,status);
            write(bold,x+55,top+28,withAlpha(ink,a),shorten(bold,title,275)); y+=63;
        }
    }
    private float receipt(Toast toast,float y,float age,boolean chat) {
        if (chat && toast.started()<=lastNotification) return 0;
        var items=new StringJoiner(", ");
        toast.delivered().forEach((item,count)->items.add(textures.receiptName(item)+(count>1?" ×"+count:"")));
        String title=ui("RewardReceived"), summary=items.toString();
        if (!toast.inviter().isEmpty()) {
            title=ui("TeamInviteFrom").replace("{sender}",toast.inviter());
            summary=s.profile().invites().get(toast.questId());
        }
        if (chat) {
            store.action("local_chat",title+": "+summary);
            lastNotification=toast.started();
            return 0;
        }
        float fade=QuestFxLayer.toastAlpha(age,3.6f,reduced);
        y+=QuestFxLayer.toastOffsetY(age,3.6f,reduced);
        int alpha=round(255*fade);
        float size=font.getFontSize(), maxWidth=max(1,min(560,w-48));
        float wrap=min(maxWidth,max(230,max(width(label,title),width(font,summary))+1)), width=wrap+28;
        float height=(float)ceil(font.calcTextSizeAY(size,Float.MAX_VALUE,wrap,summary))+39;
        float x=(w-width)/2;
        box(x,y,width,height,withAlpha(panel,alpha),withAlpha(rim,alpha));
        if (!reduced) QuestFxLayer.renderToastTimerBar(fxDraw.bind(d),x,y,width,height,age,3.6f,line,green,fade);
        small(x+14,y+8,withAlpha(green,alpha),shorten(label,title,wrap));
        d.addText(font,size,x+14,y+26,withAlpha(ink,alpha),summary,wrap);
        return height+7;
    }
    private void pinnedHud(boolean editing) {
        float scale=prefs.pinnedHudScale;
        boolean titles=prefs.pinnedHudMode.equals("titles_only");
        float row=(titles?28:42)*scale;
        int rows=min(s.pinnedQuestIds().size(),max(1,(int)((h-16-36*scale)/row)));
        float width=276*scale,height=36*scale+rows*row, maxX=max(1,w-width-16),maxY=max(1,h-height-16);
        float x=8+prefs.x*maxX,y=8+prefs.y*maxY;
        if (editing) {
            d.addRectFilled(0,0,w,h,withAlpha(bg,170));
            if (pressed(hit(x,y,width,height))) { moving=true; dragX=mx-x; dragY=my-y; }
            if (moving) {
                x=clamp(mx-dragX,8,maxX+8); y=clamp(my-dragY,8,maxY+8);
                if (!ImGui.isMouseDown(0)) {
                    prefs.x=(x-8)/maxX; prefs.y=(y-8)/maxY; savePrefs(); moving=editHud=false;
                }
            } else if (pressed(my>=0)) editHud=false;
        }
        box(x,y,width,height,panel,editing ? brass:rim);
        String title=ui(editing?"MoveHUD":"Pinned")+"   /   "+s.pinnedQuestIds().size();
        d.addText(display,display.getFontSize()*scale,x+14*scale,y+6*scale,ink,shorten(display,title,252));
        for (int i=0;i<rows;i++) {
            var q=book.quests().get(s.pinnedQuestIds().get(i));
            float top=y+32*scale+i*row;
            d.addText(font,font.getFontSize()*scale,x+(titles?14:49)*scale,top+3*scale,ink,shorten(tr(q.titleKey()),titles?248:142));
            if (titles) continue;
            icon(q.icon(),x+26*scale,top+17*scale,24*scale,255);
            var state=s.state(q.id());
            int tint=stateColor(state); float fraction=s.fraction(q);
            String pct=round(fraction*100)+"%";
            if (state!=LOCKED || !q.hideLockIcon()) status(state,x+207*scale,top+12*scale,tint);
            d.addText(label,label.getFontSize()*scale,x+(260-width(label,pct))*scale,top+4*scale,tint,pct);
            bar(x+49*scale,top+26*scale,211*scale,smooth(q,fraction),tint);
        }
    }
    private void tooltip(String value) {
        float size=label.getFontSize(),wrap=min(278,w-40), width=min(wrap,1+(float)ceil(label.calcTextSizeAX(size,Float.MAX_VALUE,wrap,value)))+24;
        float full=label.calcTextSizeAY(size,Float.MAX_VALUE,wrap,value)+22;
        float height=min(min(h-16,11*size+22),full);
        tipLimit=full-height;
        float x=clamp(mx+width+26>w?mx-width-18:mx+18,8,w-width-8), y=clamp(my+height+26>h?my-height-18:my+18,8,h-height-8);
        box(x,y,width,height,card,rim);
        d.pushClipRect(x,y+10,x+width,y+height-12,true); d.addText(label,size,x+12,y+10-tipScroll,ink,value,wrap); d.popClipRect();
        scrollbar(x+width-7,y+6,height-12,tipScroll,tipLimit);
    }

    float sx(float x) { return camera.worldToScreenX(x,cx); }
    float sy(float y) { return camera.worldToScreenY(y,cy); }
    float radius(Node n) { return theme.baseNodeSizePx()*.5f*n.quest().scale()*camera.getZoom(); }
    private void center(float x,float y,float zoom) {
        startTravel();
        float scale=GraphCamera.WORLD_UNIT_PX*zoom;
        goal=new Camera(-x*scale,-y*scale,zoom);
    }
    private boolean shown(Node n) {
        if (editor!=null) return true;
        if (!s.visible().contains(n.quest().id())) return false;
        if (n.link()) for (var z:chapter.zones()) if (!s.shown(z) && z.contains(n)) return false;
        return true;
    }
    private void frameChapter() {
        goal=GraphCamera.fit(chapter.nodes().stream().filter(this::shown).toList(),
                chapter.zones().stream().filter(z->editor!=null || s.shown(z)).toList(),chapter.canvasLabels().stream().filter(this::shown).toList(),
                l->width(display,tr(l.textKey())),right-left,editor==null?h:h-92);
        fit=false;
    }
    private boolean shown(CanvasLabel l) {
        return editor!=null || l.clickQuestId().isEmpty() || s.visible().contains(l.clickQuestId());
    }
    void graph() {
        boolean over=hit(left,0,right-left,h) && !hit(right-224,h-45,212,33);
        if (fit) {
            frameChapter();
            if (editor==null && !s.cameras().containsKey(chapter.id()) && jump==null && !chapter.autofocusQuestId().isEmpty())
                for (var n:chapter.nodes()) if (shown(n) && n.quest().id().equals(chapter.autofocusQuestId())) {
                    float zoom=1;
                    for (var l:chapter.canvasLabels()) if (shown(l)) {
                        float delta=abs(l.y()-n.y())*GraphCamera.WORLD_UNIT_PX+display.getFontSize()*l.scale()/2;
                        zoom=min(zoom,(cy-24)/delta);
                    }
                    center(n.x(),n.y(),max(min(goal.zoom(),1),zoom));
                }
            camera.approach(goal,1); goal=null; cameraDirty=editor==null;
        }
        if (jump!=null) {
            for (var n : chapter.nodes()) if (n.quest().id().equals(jump)) center(n.x(),n.y(),1.05f);
            jump=null;
        }
        if (over && wheel!=0) zoom(wheel,mx,my);
        if (goal!=null) {
            panSpring.step(goal.panX(),goal.panY(),dt,reduced);
            camera.set(panSpring.x(),panSpring.y(),zoomSpring.step(goal.zoom(),dt,reduced));
            cameraDirty=editor==null;
            if (abs(camera.getPanX()-goal.panX())+abs(camera.getPanY()-goal.panY())<.2f && abs(goal.zoom()-camera.getZoom())<.001f) {
                camera.approach(goal,1); goal=null;
            }
        }
        hovered=null;
        if (over && !dragging) for (var n : chapter.nodes()) {
            float dx=mx-sx(n.x()),dy=my-sy(n.y()),bound=radius(n)+7;
            if (abs(dx)>bound || abs(dy)>bound || !shown(n)) continue;
            float distance=(float)hypot(dx,dy);
            if (distance==0 || distance<=extent(n,dx/distance,dy/distance)) hovered=n;
        }
        if (editor!=null) {
            editor.canvas(hovered,over);
            return;
        }
        String targetId=null;
        if (over && hovered==null && click) for (var l:chapter.canvasLabels()) {
            if (!l.clickQuestId().isEmpty() && s.visible().contains(l.clickQuestId()) && canvasLabel(l,false)) {
                targetId=l.clickQuestId(); click=false; break;
            }
        }
        if (over && hovered==null && targetId==null && ImGui.isMouseDoubleClicked(0)) { fit=true; selected=null; click=false; }
        if (pressed(over)) {
            if (hovered!=null) targetId=hovered.quest().id();
            else { selected=null; dragging=true; }
        }
        if (over && ImGui.isMouseClicked(2)) dragging=true;
        if (blocked && !ImGui.isMouseDown(0) && !ImGui.isMouseDown(2)) dragging=false;
        if (dragging && selected==null && !searching && sheet==Panel.NONE) {
            dragging=ImGui.isMouseDown(0) || ImGui.isMouseDown(2);
            if (dragging) {
                goal=null; cameraDirty=true;
                camera.panByScreenDelta(ImGui.getIO().getMouseDeltaX(),ImGui.getIO().getMouseDeltaY());
            }
        }
        if (cameraDirty && goal==null && !dragging) rememberCamera();
        String target=hovered==null ? selected : hovered.quest().id();
        if (!Objects.equals(target,focus)) {
            focus=target; bump=0;
            if (focus!=null) chain=book.chain(focus);
        }
        dim+=((focus==null ? 0 : 1)-dim)*ease; bump+=(1-bump)*ease;
        d.pushClipRect(left,0,right,h,true);
        pattern();
        for (var e : chapter.edges()) edge(e);
        int ordinal=0;
        for (var z : chapter.zones()) {
            if (!s.shown(z)) continue;
            ordinal++;
            float x=sx(z.x()),y=sy(z.y())-31,end=sx(z.x()+z.w());
            if (end<left || x>right || y+32<0 || y>h || camera.getZoom()<=.48f || end-x<72) continue;
            String title=tr(z.labelKey()).toUpperCase(Locale.ROOT);
            int slash=title.indexOf('/');
            String number=(ordinal<10?"0":"")+ordinal;
            if (slash>0 && slash<7 && Character.isDigit(title.charAt(0))) {
                number=title.substring(0,slash).strip(); title=title.substring(slash+1).strip();
            }
            d.addRectFilled(x-3,y,end,y+30,bg);
            write(bold,x,y+5,muted,number);
            float tx=x+width(bold,number)+16;
            heading(tx,y,shorten(display,title,end-tx)); rule(x,y+31,end);
        }
        for (var l:chapter.canvasLabels()) if (shown(l)) canvasLabel(l,true);
        drawn=0;
        for (var n : chapter.nodes()) {
            float x=sx(n.x()),y=sy(n.y()),r=radius(n);
            if (!GraphCamera.isNodeVisible(x,y,r+86,left,0,right,h) || !shown(n)) continue;
            drawNode(n,x,y,drawRadius(n),n==hovered); drawn++;
        }
        fx.renderGraph(fxDraw.bind(d),camera.getPanX(),camera.getPanY(),camera.getZoom(),cx,cy);
        fade=reduced?0:max(0,fade-dt/.12f);
        if (fade>0) d.addRectFilled(left,0,right,h,withAlpha(bg,round(fade*205)));
        d.popClipRect();
        zoomControls();
        if (targetId!=null) select(targetId);
        if (hovered!=null && !hovered.quest().id().equals(selected) && !ImGui.isMouseDown(0)) nodeTip(hovered);
    }
    private void pattern() {
        if (prefs.canvasPattern.equals("none")) return;
        boolean tile=prefs.canvasPattern.equals("tile");
        float step=max(24,54*camera.getZoom()),span=tile?step*2:step;
        int tint=withAlpha(rim,tile?40:27);
        boolean odd=false;
        for (float y=sy(0)%(step*2)-step*2;y<h;y+=step) {
            d.addRectFilled(left,snap(y),right,snap(y)+pixel,tint);
            if (tile) for (float x=sx(0)%span+(odd?step:0)-span;x<right;x+=span)
                d.addRectFilled(snap(x),snap(y),snap(x)+pixel,snap(y+step),tint);
            odd=!odd;
        }
        if (!tile) for (float x=left+(sx(0)-left)%step;x<right;x+=step)
            d.addRectFilled(snap(x),0,snap(x)+pixel,h,tint);
    }
    boolean canvasLabel(CanvasLabel l,boolean draw) {
        String title=tr(l.textKey());
        float size=round(display.getFontSize()*l.scale()*camera.getZoom());
        if (size<12) return false;
        float span=display.calcTextSizeAX(size,Float.MAX_VALUE,0,title),x=sx(l.x())-span/2,y=sy(l.y())-size/2;
        boolean hot=hit(x,y,span,size);
        if (draw) {
            d.addRectFilled(x-4,y,x+span+4,y+size,bg);
            int tint=l.color()==0?ink:brass;
            d.addText(display,size,round(x),round(y),tint,title);
            if (hot && !l.clickQuestId().isEmpty()) d.addLine(x,y+size,x+span,y+size,tint);
        }
        return hot;
    }
    void startTravel() {
        goal=null;
        panSpring.snap(camera.getPanX(),camera.getPanY()); zoomSpring.snap(camera.getZoom());
    }
    private void zoom(float step,float x,float y) {
        if (goal==null) { startTravel(); targetCamera.set(camera.getPanX(),camera.getPanY(),camera.getZoom()); }
        else targetCamera.approach(goal,1);
        targetCamera.zoomAtCursor(step,x,y,cx,cy); goal=targetCamera.position();
    }
    private void plus(float x,float y,int tint,boolean vertical) {
        var draw=fxDraw.bind(d);
        draw.line(x-6,y,x+6,y,tint,1.6f);
        if (vertical) draw.line(x,y-6,x,y+6,tint,1.6f);
    }
    void zoomControls() {
        float x=right-224,y=h-45;
        box(x,y,212,33,panel,rim);
        String pct=round(camera.getZoom()*100)+"%";
        write(bold,x+63-width(bold,pct)/2,y+7,ink,pct);
        if (pressed(hit(x+34,y,58,33))) center(camera.screenToWorldX(cx,cx),camera.screenToWorldY(cy,cy),1);
        for (int dir=-1;dir<=1;dir+=2) {
            float center=x+63+dir*46;
            boolean hover=hit(center-16,y,32,33);
            if (hover) d.addRectFilled(center-16,y+1,center+16,y+32,card);
            plus(center,y+16.5f,ink,dir>0);
            if (pressed(hover)) zoom(dir,cx,cy);
        }
        boolean hover=hit(x+126,y,85,33);
        if (hover) d.addRectFilled(x+126,y+1,x+211,y+32,card);
        d.addLine(x+126,y,x+126,y+33,rim);
        String title=ui("Fit");
        small(x+169-width(label,title)/2,y+8,ink,title);
        if (pressed(hover)) fit=true;
    }
    private void status(QuestState state,float x,float y,int tint) {
        switch (state) {
            case EXCLUDED -> glyph("Close",x,y,tint);
            case CLAIMED -> glyph("check",x,y,tint);
            case AVAILABLE -> glyph("Forward",x,y,tint);
            case COMPLETE_UNCLAIMED -> glyph("ClaimAll",x,y,tint);
            case LOCKED -> glyph("lock",x,y,tint);
            case IN_PROGRESS -> glyph("compass",x,y,tint);
        }
    }
    private float drawRadius(Node n) {
        float r=radius(n)*(editor==null?fx.nodeUnlockScale(n.quest().id()):1);
        return n==hovered && !GraphCamera.compact(r) ? r*(1+(theme.hoverScale()-1)*bump):r;
    }
    private float extent(Node n,float dx,float dy) {
        float r=drawRadius(n);
        if (GraphCamera.compact(r)) return max(1.5f,r);
        var q=n.quest();
        if (!q.shape().equals("none") && (n==hovered || q.id().equals(selected) || !q.tier().equals("standard"))) r+=5;
        return NodeShape.rim(q.shape(),dx,dy,r)*r+theme.borderThicknessPx()*.5f;
    }
    void edge(Edge edge) {
        Node a=edge.from(), b=edge.to();
        float x=sx(a.x()),y=sy(a.y()),u=sx(b.x()),v=sy(b.y());
        if (max(x,u)<left-12 || min(x,u)>right+12 || max(y,v)<-12 || min(y,v)>h+12) return;
        String from=a.quest().id(), to=b.quest().id();
        if (!shown(a) || !shown(b)) return;
        boolean hidden=editor==null && (a.quest().hideDependentLines() || b.quest().hideDependencyLines());
        if (hidden && hovered!=a && hovered!=b) return;
        float dx=u-x,dy=v-y,len=(float)hypot(dx,dy);
        float detail=clamp(camera.getZoom()*2,.15f,1);
        if (len < radius(a)+radius(b)+8*detail) return;
        boolean hot=focus!=null && chain.contains(from) && chain.contains(to);
        int col=edges.get(s.state(from).done()?"edge_completed":s.state(to).blocked()?"edge_locked":"edge_unlocked");
        if (hot) col=edges.get(from.equals(focus)?"dependencyRequiredForColor":"dependencyRequiresColor");
        else if (focus!=null) col=edges.get("edge_locked");
        if (hidden) col=withAlpha(col,round(255*bump));
        float thick=max(1,theme.edgeThicknessPx()*detail)+(hot ? 1:0);
        boolean vertical=abs(dy)>abs(dx) && abs(dx)<radius(a)+radius(b)+25;
        if (prefs.edgeStyle.equals("orthogonal") && abs(dy)>.7f*abs(dx) && abs(dy)>radius(a)+radius(b)+25) vertical=true;
        boolean chevron=prefs.edgeStyle.equals("chevron") && detail>.6f;
        boolean straight=chevron || prefs.edgeStyle.equals("straight") || vertical && prefs.edgeStyle.equals("bezier");
        float ax=straight ? dx/len : vertical?0:signum(dx), ay=straight ? dy/len : vertical?signum(dy):0;
        float start=extent(a,ax,ay),end=extent(b,-ax,-ay);
        if (len<=start+end) return;
        x+=ax*start; y+=ay*start; u-=ax*end; v-=ay*end;
        if (chevron) {
            float length=len-start-end, step=max(9,14*detail), wing=step*.34f;
            float phase=reduced?0:(fx.flowClock()*(hot?(from.equals(focus)?64:44):9))%step;
            float bound=(float)hypot(w,h)/2+step;
            float mid=(cx-x)*ax+(cy-y)*ay;
            float first=max(0,(float)floor((mid-bound)/step))*step+phase;
            float last=min(length-wing,mid+bound);
            for (int i=0;i<ceil(2*bound/step)+2;i++) {
                float t=first+i*step;
                if (t>=last) break;
                float px=x+t*ax,py=y+t*ay;
                d.addLine(px-ay*wing,py+ax*wing,px+ax*wing,py+ay*wing,col,thick);
                d.addLine(px+ay*wing,py-ax*wing,px+ax*wing,py+ay*wing,col,thick);
            }
            return;
        }
        float mid=(x+u)/2;
        if (straight) d.addLine(x,y,u,v,col,thick);
        else if (vertical) {
            mid=abs(dx)>radius(a)+radius(b)+25 ? y+(v-y)*.65f : (y+v)/2;
            d.addLine(x,y,x,mid,col,thick); d.addLine(x,mid,u,mid,col,thick); d.addLine(u,mid,u,v,col,thick);
        } else if (prefs.edgeStyle.equals("orthogonal")) {
            d.addLine(x,y,mid,y,col,thick); d.addLine(mid,y,mid,v,col,thick); d.addLine(mid,v,u,v,col,thick);
        } else d.addBezierCubic(x,y,mid,y,mid,v,u,v,col,thick,20);
        if (hot && !reduced) {
            boolean up=!from.equals(focus);
            if (straight) fx.renderStraightEdgeFlow(fxDraw.bind(d),x,y,u,v,up,ink,thick,camera.getZoom(),false);
            else if (!vertical && prefs.edgeStyle.equals("orthogonal"))
                fx.renderOrthogonalEdgeFlow(fxDraw.bind(d),x,y,mid,u,v,up,ink,thick,camera.getZoom(),false);
            else {
                if (vertical) {
                    edgeX[0]=edgeX[1]=x; edgeX[2]=edgeX[3]=u;
                    edgeY[0]=y; edgeY[1]=edgeY[2]=mid; edgeY[3]=v;
                } else for (int i=0;i<=20;i++) {
                    float t=i/20f,k=1-t;
                    edgeX[i]=k*k*k*x+3*t*k*mid+t*t*t*u;
                    edgeY[i]=y+(v-y)*t*t*(3-2*t);
                }
                fx.renderEdgeFlow(fxDraw.bind(d),edgeX,edgeY,vertical?4:21,up,ink,thick,camera.getZoom(),false);
            }
        }
        ax*=detail; ay*=detail;
        float bx=u-ax*9,by=v-ay*9;
        d.addTriangleFilled(u,v,bx-ay*5,by+ax*5,bx+ay*5,by-ax*5,col);
    }
    void drawNode(Node n,float x,float y,float r,boolean hover) {
        Quest q=n.quest(); String id=q.id(); QuestState state=editor!=null?AVAILABLE:s.state(id);
        boolean active=id.equals(selected) || hover, large=!q.tier().equals("standard");
        boolean filtered=editor==null && !active && !matches.contains(id);
        boolean outside=!active && !chain.contains(id);
        int alpha=filtered?58:outside?(int)(255-162*dim):255;
        if (editor==null) alpha=round(alpha*fx.nodeUnlockAlpha(id));
        int tint=filtered || outside && focus!=null?muted:stateColor(state);
        if (GraphCamera.compact(r)) {
            d.addCircleFilled(x,y,max(1.5f,r),active ? brass:tint,10);
            return;
        }
        if (q.optional()) for (int i=0;i<18;i++) {
            d.pathArcTo(x,y,r+10,i*TAU/18,(i+.57f)*TAU/18,3); d.pathStroke(tint,0,1.6f);
        }
        if (large || active) shape(q.shape(),x,y,r+5,0,active ? brass : tint,1.4f);
        float stroke=theme.borderThicknessPx()+(state==COMPLETE_UNCLAIMED?1:0);
        shape(q.shape(),x,y,r,iconWell,tint,stroke);
        icon(q.icon(),x,y,NodeShape.iconSize(q.shape(),r,q.iconScale(),stroke),state.blocked() ? alpha*3/4 : alpha);
        if (state==IN_PROGRESS) {
            float end=TAU*smooth(q,s.fraction(q))-TAU/4;
            d.pathArcTo(x,y,r+6,-TAU/4,end,32); d.pathStroke(tint,0,3);
        }
        float corner=NodeShape.cornerX(q.shape(),r,q.optional());
        if (n.link()) glyph("link",x-corner,y-r,tint,16);
        boolean showLabel=editor!=null ? active || camera.getZoom()>.7f : prefs.showLabelsMode.equals("always") || prefs.showLabelsMode.equals("auto") && (active || camera.getZoom()>.52f);
        boolean mark=editor==null && (state!=LOCKED || !q.hideLockIcon());
        if (state.done() || state.blocked() && mark) {
            d.addRectFilled(x+corner-7,y-r-7,x+corner+7,y-r+7,bg);
            glyph(state.done()?"check":state==EXCLUDED?"Close":"lock",x+corner,y-r,state.done()?green:tint,16);
        }
        if (state==COMPLETE_UNCLAIMED) {
            d.addRectFilled(x+corner-7,y+r-7,x+corner+7,y+r+7,bg);
            glyph("gift",x+corner,y+r,brass,16);
        }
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
            float top=round(y+max(r+(active||large?5:0),q.optional()?r+10:state==IN_PROGRESS?r+6:0)+15);
            // Leave room for the 9 px arrowhead, then mask the link around both text lines.
            d.addRectFilled(x-half-6,top-6,x+half+6,top+size*(second.isEmpty()?1:2)+8,withAlpha(bg,255));
            int color=active?brass:tint;
            if (!active && state==AVAILABLE) for (String tag:q.tags()) if (theme.tagColors().containsKey(tag)) {
                color=brass; break;
            }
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
        StringBuilder progress=new StringBuilder();
        for (var t:s.tasks(q)) {
            int current=s.value(q,t);
            if (current>=t.target()) done++;
            progress.append('\n').append(taskTitle(t)).append("  ");
            if (t.type()==TaskType.FLUID) progress.append(fluidRatio(t,fluidReading(q,t,current)));
            else progress.append(current).append('/').append(t.target());
        }
        String tasks=ItemInspection.anyOne(q.tasks())?oneOf(q):ui("Tasks")+"  "+done+"/"+q.tasks().size();
        hint=tr(q.titleKey())+"\n"+ui(s.state(q.id()).name())+"   /   "+ui(q.tier())+"\n"+tasks
                +"     "+ui("Rewards")+"  "+s.rewards(q).size()+(q.optional()?"   /   "+ui("OPTIONAL"):"")+(n.link()?"   /   "+ui("Link"):"")+progress;
    }
    private String oneOf(Quest q) { return ui("AnyOne").replace("{count}",Integer.toString(q.tasks().size())); }
    private void modal(Quest q) {
        modalAge+=dt;
        boolean snap=reduced || modalAge>=MODAL_ALPHA_SEC;
        modalSize=modalScale(modalSpring.step(1,dt,snap),snap);
        float modalOpacity=modalAlpha(modalAge,snap);
        if (!snap) { click=context=false; inspectKey=0; }
        float width=modalWidth(),x=(w-width)/2,height=modalHeight(q),y=(h-height)/2;
        var state=s.state(q.id());
        boolean backdrop=!blocked && my>=0 && !overQuest();
        d.addRectFilled(0,0,w,h,withAlpha(0x00090605,round(153*modalOpacity)));
        if (pressed(backdrop)) { visit(chapter,null); return; }
        surface(x,y,width,height);
        int tint=stateColor(state);
        d.addRectFilled(x+pixel,y+pixel,x+width-pixel,y+85,card);
        d.addLine(x,y+85,x+width,y+85,line);
        box(x+17,y+14,58,58,iconWell,rim); icon(q.icon(),x+46,y+43,44,255);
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
        for (var t:s.tasks(q)) if ((t.type()==TaskType.VISIT || t.type()==TaskType.DRIVE)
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
        String steps=q.sequentialTasks()?ui("Sequence")+"  "+s.tasks(q).size()+"/"+q.tasks().size():ui(q.tasks().stream().allMatch(t->t.type()==TaskType.ITEM || t.type()==TaskType.FLUID)?"Collect":"Tasks");
        boolean anyOne=ItemInspection.anyOne(q.tasks());
        section(a,top-31,anyOne?oneOf(q):steps,taskWidth);
        section(b,top-31,ui("Rewards"),rewardWidth);
        d.addLine(b-13,top-27,b-13,bottom,line);
        boolean inside=hit(x,top,width,bottom-top),prior=blocked;
        if (inside && wheel!=0) {
            bodyScroll=clamp(bodyScroll-wheel*45,0,bodyLimit);
            click=context=false; inspectKey=0; KnoxQuestOverlay.discardClicks();
        }
        blocked=!inside;
        d.pushClipRect(x,top,x+width,bottom,true);
        float row=top-bodyScroll;
        for (var t:s.tasks(q)) { task(q,t,a,row,taskWidth,anyOne); row+=82; }
        if (q.maxCompletableDependents()>0) {
            small(a,row+2,sub,ui("BranchLimit")+"  "+q.maxCompletableDependents()); row+=27;
        }
        if (dev) {
            small(a,row+2,muted,"ID: "+q.id()+"   /   Shape: "+q.shape());
            if (store.admin()) {
                float half=(taskWidth-6)/2;
                if (button(a,row+25,half,30,ui("DevComplete"),false,!state.blocked())) intents.preview(q.id());
                boolean confirm=ImGui.getTime()<confirmReset;
                if (button(a+half+6,row+25,half,30,ui(confirm?"ConfirmReset":"Reset"),false,s.profile().owner().isEmpty())) {
                    if (confirm) { store.reset(); confirmReset=0; } else confirmReset=ImGui.getTime()+3;
                }
            }
            row+=64;
        }
        float endY=rewards(q,b,top-bodyScroll,rewardWidth,bottom-bodyScroll);
        fx.renderScreen(fxDraw.bind(d));
        bodyLimit=max(0,max(row-6,endY)+bodyScroll-bottom);
        d.popClipRect(); blocked=prior;
        scrollbar(x+width-7,top,bottom-top,bodyScroll,bodyLimit);
        wings(q,x,y,width);
        if (modalOpacity<1) d.addRectFilled(x,y,x+width,y+height,withAlpha(bg,round(255*(1-modalOpacity))));
    }
    private float modalWidth() { return min(min(804,w-320),max(688,w-396))*modalSize; }
    private float wingWidth(float margin) { return min(248,margin-TOOLS-8); }
    private float modalHeight(Quest q) {
        int slots=0, rows=0;
        for (var r:s.rewards(q)) {
            if (r.type()==RewardType.CHOICE) {
                rows+=(slots+3)/4+1+(book.tables().get(r.tableId()).entries().size()+3)/4; slots=0;
            } else slots++;
        }
        float content=max(s.tasks(q).size()*82+(dev?64:0)+(q.maxCompletableDependents()>0?27:0),max(186,(rows+(slots+3)/4)*62+55));
        return min(h-36,208+content)*modalSize;
    }
    private boolean overQuest() {
        float width=modalWidth(),x=(w-width)/2,height=modalHeight(book.quests().get(selected)),y=(h-height)/2;
        if (mx>=x && mx<x+width && my>=y && my<y+height) return true;
        float side=mx<x?x-mx:mx-x-width;
        if (side<0 || side>wingWidth(x)-pixel || my<y+128) return false;
        int rows=wingRows(s.wingIds(book.quests().get(selected),mx<x?-1:1).size(),y+128);
        return rows>0 && my<y+170+rows*52;
    }
    private int wingRows(int count,float top) { return min(count,max(1,(int)((h-top-54)/52))); }
    private void wings(Quest q,float x,float y,float width) {
        float size=wingWidth(x);
        boolean compact=size<200;
        for (int dir=-1;dir<=1;dir+=2) {
            var ids=s.wingIds(q,dir);
            if (ids.isEmpty()) continue;
            float px=dir<0?x-size+pixel:x+width-pixel, py=y+128;
            int rows=wingRows(ids.size(),py);
            float height=42+rows*52;
            int offset=(int)clamp((dir<0?beforeOffset:afterOffset)-(hit(px,py,size,height)?wheel:0),0,ids.size()-rows);
            if (dir<0) beforeOffset=offset; else afterOffset=offset;
            surface(px,py,size,height);
            d.addRectFilled(px+pixel,py+pixel,px+size-pixel,py+40,card);
            write(bold,px+12,py+11,ink,shorten(bold,ui(dir<0?"Requires":"Unlocks"),size-46));
            glyph(dir<0?"Back":"Forward",px+size-19,py+20,sub);
            for (int i=0;i<rows;i++) {
                var target=book.quests().get(ids.get(offset+i)); float top=py+41+i*52;
                boolean hot=hit(px+5,top,size-10,50);
                if (hot) d.addRectFilled(px+5,top,px+size-5,top+50,card);
                if (!compact) icon(target.icon(),px+23,top+25,24,255);
                var state=s.state(target.id());
                if (state!=LOCKED || !target.hideLockIcon()) status(state,px+size-20,top+25,stateColor(state));
                String title=tr(target.titleKey());
                float tx=px+(compact?10:43), limit=px+size-34-tx;
                ImFont face=compact?label:font;
                String first=shorten(face,title,limit);
                int split=first.equals(title)?-1:title.lastIndexOf(' ',first.length());
                if (split>0) {
                    write(face,tx,top+6,stateColor(state),title.substring(0,split));
                    write(face,tx,top+26,stateColor(state),shorten(face,title.substring(split+1),limit));
                } else {
                    write(face,tx,top+6,stateColor(state),first);
                    small(tx,top+27,muted,shorten(label,chapterTitle(target.chapterId()),limit));
                }
                if (hot) hint=title+"\n"+chapterTitle(target.chapterId());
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
        float height=rich(spans,x,y-descScroll,width,inside,true);
        d.popClipRect(); descLimit=max(0,height-58);
        scrollbar(x+width-2,y,58,descScroll,descLimit);
    }
    float rich(List<Markup.Span> parts,float x,float y,float width,boolean interactive,boolean draw) {
        float px=x, py=y;
        for (var span:parts) {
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
                if (draw) write(face,px,py,col,word);
                if (link && draw && interactive) {
                    boolean hover=hit(px,py,len+3,18);
                    d.addLine(px,py+17,px+len,py+17,hover?ink:brass,hover?2:1);
                    if (pressed(hover)) { select(span.quest()); return 0; }
                }
                px+=len; i=j;
            }
        }
        return py-y+20;
    }
    private void section(float x,float y,String title,float width) {
        title=title.toUpperCase(Locale.ROOT);
        heading(x,y,title); rule(x+width(display,title)+14,y+13,x+width);
    }
    private String taskTitle(TaskSpec t) {
        String id=switch(t.type()) {
            case SKILL -> (String)t.params().get("perk");
            case FLUID -> (String)t.params().get("fluid");
            case CRAFT,BUILD -> (String)t.params().getOrDefault("target",t.params().get("targets") instanceof List<?> ids?ids.getFirst():"");
            default -> "";
        };
        String resource=ItemLookup.current.name(t.type().name(),id);
        if (id.isEmpty() && "BARRICADE".equals(t.params().get("action"))) resource=ui("Inspector_BARRICADE");
        return ItemInspection.title(t,book,this::optional,textures::name,resource);
    }
    private void task(Quest q,TaskSpec t,float x,float y,float width,boolean anyOne) {
        var state=s.state(q.id()); int cur=s.value(q,t); boolean done=cur>=t.target();
        boolean check=t.type()==TaskType.CHECKMARK, fluid=t.type()==TaskType.FLUID;
        box(x,y+7,48,48,iconWell,rim);
        icon(t.icon().isEmpty()?q.icon():t.icon(),x+24,y+31,34,255);
        boolean manual=switch(t.type()) {
            case CHECKMARK, ITEM, FLUID -> true;
            case SKILL, STAGE, SURVIVE, VISIT -> q.repeatable();
            default -> false;
        };
        boolean enabled=canSubmit() && !state.blocked() && (store.previewOnly()?check && state!=CLAIMED:manual && !done);
        float end=x+width;
        boolean action=manual && (!done || enabled), stacked=action && width<380;
        if (action) {
            end-=99;
            if (button(end,y+(stacked?29:16),99,31,ui(check?(store.previewOnly()&&done?"Undo":"CheckmarkAction"):t.consume()?"Submit":"Check"),false,enabled,!enabled))
                intents.toggleCheck(q.id(),t.id());
        } else if (done) { status(CLAIMED,end-9,y+31,green); end-=22; }
        float progress;
        String number;
        if (fluid) {
            long millilitres=fluidReading(q,t,cur);
            progress=millilitres/1000f;
            number=fluidRatio(t,millilitres);
        } else {
            if (t.consume() && !done) cur=s.progress().getOrDefault("h:"+q.id()+":"+t.id(),cur);
            progress=cur;
            number=cur+" / "+t.target();
        }
        float tx=end-9-width(bold,number);
        write(bold,tx,y+(stacked?35:22),done?green:ink,number);
        String title=taskTitle(t);
        String note=t.optional() && !anyOne?ui("OPTIONAL"):t.consume()?ui("Consume"):t.type()==TaskType.ITEM || t.type()==TaskType.FLUID?ui("Detect"):"";
        if (!t.bonusRewards().isEmpty()) {
            var bonus=t.bonusRewards().getFirst();
            note+="   +"+(bonus.type()==RewardType.XP?bonus.count()+" XP":t.bonusRewards().size()+(stacked?"":" "+ui("Bonus")));
        }
        float space=stacked?width-60:tx-x-68;
        String rowTitle=t.params().containsKey("items") && !title.equals(optional(t.labelKey()).strip())
                ?ItemInspection.fitTitle(title,space,v->width(bold,v),(v,limit)->shorten(bold,v,limit)):shorten(bold,title,space);
        write(bold,x+60,y+(stacked?5:note.isEmpty()?22:10),ink,rowTitle);
        small(x+60,y+35,t.optional()?brass:muted,shorten(label,note,tx-x-68));
        if (hit(x,y,end-x,55) || stacked && hit(end,y,99,29)) {
            hint=title+(manual?"":"\n"+ui("TrackerTip"));
            for (var bonus:t.bonusRewards()) hint+="\n"+itemName(bonus);
            var ids=ItemInspection.accepted(t);
            String id=ids.isEmpty()?t.icon():ids.getFirst();
            if (!id.isBlank()) {
                String alternatives=ItemInspection.alternatives(ids,textures::name);
                if (!alternatives.isEmpty()) alternatives=ui("AlternativeItems").replace("{count}",Integer.toString(ids.size()-1))+"\n"+ui("Accepted")+": "+alternatives;
                boolean submit=t.type()==TaskType.ITEM || t.type()==TaskType.FLUID;
                String rule=submit?ui(t.consume()?"Spent":"Detect"):title;
                inspector.slot(id,t.type()==TaskType.ITEM?t.target():1,rule,optional(t.hintKey()),alternatives,false);
            } else if (!t.hintKey().isEmpty()) inspector.note(hint,optional(t.hintKey()));
        }
        if (!done && progress>0) bar(x,y+66,width,smooth(t,progress/t.target()),ink);
        else rule(x,y+66,x+width);
    }
    private long fluidReading(Quest q,TaskSpec t,int progress) {
        return progress>=t.target()?1000L*t.target():max(1000L*progress,s.progress().getOrDefault("v:"+q.id()+":"+t.id(),0));
    }
    private String fluidRatio(TaskSpec t,long millilitres) {
        return litres(millilitres)+" / "+litres(1000L*t.target())+" "+ui("Litre");
    }
    private String litres(long millilitres) {
        String value=java.math.BigDecimal.valueOf(millilitres,3).stripTrailingZeros().toPlainString();
        if (value.indexOf('.')<0) value+=".0";
        return language.equals("RU")?value.replace('.',','):value;
    }
    private float rewards(Quest q,float x,float y,float width,float bottom) {
        var state=s.state(q.id()); boolean eligible=canSubmit() && state==COMPLETE_UNCLAIMED;
        int cols=max(1,(int)((width+10)/62)),slot=0;
        for (var r:s.rewards(q)) {
            if (r.type()==RewardType.CHOICE) {
                if (slot>0) { y+=64; slot=0; }
                var options=book.tables().get(r.tableId()).entries(); int chosen=s.choice(q,r);
                eligible &= chosen>=0 || s.claimed(q,r);
                write(bold,x,y+2,ink,shorten(bold,itemName(r),width-(chosen>=0?120:0)));
                if (chosen>=0) {
                    float tx=x+width-width(bold,ui("Selected"));
                    status(CLAIMED,tx-14,y+10,brass); write(bold,tx,y+2,brass,ui("Selected"));
                }
                y+=30;
                for (int i=0;i<options.size();i++) {
                    float px=x+slot*62;
                    tile(px,y,q,options.get(i),chosen==i,r);
                    if (state==COMPLETE_UNCLAIMED && !s.claimed(q,r) && pressed(hit(px,y,52,52))) {
                        intents.choose(q.id(),r.id(),i);
                    }
                    if (++slot==cols) { slot=0; y+=64; }
                }
                if (slot>0) { slot=0; y+=64; }
            } else if (r.type()==RewardType.XP) {
                if (slot>0) { y+=64; slot=0; }
                String value="+"+r.count()+" XP";
                write(bold,x+width-width(bold,value),y+5,ink,value);
                text(x,y+5,sub,shorten(perkName(r),width-width(bold,value)-12));
                if (hit(x,y,width,30)) hint=itemName(r)+(r.teamReward()?"\n"+ui("TeamReward"):"");
                if (hit(x,y,width,30) && !r.hintKey().isEmpty()) inspector.note(hint,optional(r.hintKey()));
                y+=34;
            } else {
                tile(x+slot*62,y,q,r,false,null);
                if (++slot==cols) { slot=0; y+=64; }
            }
        }
        if (slot>0) y+=64;
        if (state==CLAIMED) return y;
        y=max(y+6,bottom-41);
        if (!eligible && hit(x,y,width,40)) hint=ui(state!=COMPLETE_UNCLAIMED?"ClaimTasks":canSubmit()?"ClaimChoose":"EditorSync");
        if (button(x,y,width,40,ui("Claim"),true,eligible,!eligible)) intents.claim(q.id());
        return y+41;
    }

    private String perkName(RewardSpec r) {
        String title=optional(r.labelKey());
        if (!title.isBlank()) return title;
        String perk=(String)r.params().get("perk"), key="IGUI_KnoxQuest_Perk_"+perk;
        if (book.fallback().containsKey(key)) return tr(key);
        return ItemLookup.current.name("SKILL",perk);
    }
    String itemName(RewardSpec r) {
        if (r.type()==RewardType.XP) return perkName(r)+"  +"+r.count()+" XP";
        String title=optional(r.labelKey());
        if (r.type()==RewardType.ITEM) {
            if (title.isBlank()) title=textures.name((String)r.params().get("item"))+(r.count()>1?"  ×"+r.count():"");
            return inspector.withFluid(r,title);
        }
        if (!title.isBlank()) return title;
        if (r.type()==RewardType.RECIPE) return ItemLookup.current.name("CRAFT",(String)r.params().get("recipe"));
        if (r.type()==RewardType.MAP_REVEAL) return ui("Inspector_MAP_REVEAL");
        if (r.type()==RewardType.TITLE || r.type()==RewardType.TRAIT || r.type()==RewardType.STAGE)
            return ui(r.type()==RewardType.STAGE?"STAGE":"Inspector_"+r.type())+": "+r.params().get(r.type().name().toLowerCase(Locale.ROOT));
        return ui(r.type().name());
    }
    private void tile(float x,float y,Quest q,RewardSpec r,boolean selected,RewardSpec choice) {
        boolean option=choice!=null;
        if (!reduced && previous!=null && previous.claimedRewards()!=s.claimedRewards() && (!option || selected)) {
            var reward=option?choice:r;
            if (s.claimed(q,reward) && !previous.claimed(q,reward)) fx.spawnClaimFlash(x,y,52,52,brass);
        }
        boolean hover=hit(x,y,52,52);
        box(x,y,52,52,iconWell,selected?brass:hover?ink:rim);
        if (selected) d.addRect(x-1,y-1,x+53,y+53,brass,0,0,2);
        icon(r.icon().isEmpty()?q.icon():r.icon(),x+26,y+26,44,255);
        String count=switch(r.type()) {
            case ITEM,LOOT_CRATE -> ItemInspection.stack(r.count()); case XP -> "+"+r.count()+" XP";
            case ALL_TABLE -> ItemInspection.stack(book.tables().get(r.tableId()).entries().size());
            case TITLE,RECIPE,TRAIT,STAGE,MAP_REVEAL -> "";
            default -> ItemInspection.stack(book.tables().get(r.tableId()).rolls());
        };
        if (width(label,count)>45 && r.type()==RewardType.XP) count="+"+r.count();
        if (!count.isEmpty()) {
            float tx=round(x+49-width(label,count)),ty=round(y+50-label.getFontSize());
            for (int dx=-1;dx<=1;dx++) for (int dy=-1;dy<=1;dy++) if (dx!=0 || dy!=0)
                d.addText(label,label.getFontSize(),tx+dx*pixel,ty+dy*pixel,0xff101010,count);
            small(tx,ty,0xffffffff,count);
        }
        if (hover) {
            hint=itemName(r)+((choice==null?r:choice).teamReward()?"\n"+ui("TeamReward"):"");
            if (r.tableId().isEmpty()) inspector.reward(r,choice);
            if (!r.tableId().isEmpty()) {
                var table=book.tables().get(r.tableId());
                double weight=table.entries().stream().mapToDouble(RewardSpec::weight).sum();
                var details=new StringBuilder(hint).append("\n").append(tr(table.titleKey()));
                for (var entry:table.entries()) details.append('\n').append(itemName(entry)).append(r.type()==RewardType.ALL_TABLE ? "" :
                        "    "+round(100*entry.weight()/weight)+"%");
                hint=details.append('\n').append(ui("OpenTable")).toString();
                inspector.note(hint,optional(r.hintKey()));
                if (pressed(true)) inspector.openTable(r);
            }
        }
    }

}
