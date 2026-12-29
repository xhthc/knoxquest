package io.github.xhthc.knoxquest.ui;

import imgui.ImGui;
import io.github.xhthc.knoxquest.core.*;
import io.github.xhthc.knoxquest.editor.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static io.github.xhthc.knoxquest.core.QuestModel.*;
import static io.github.xhthc.knoxquest.editor.EditSession.*;
import static java.lang.Math.*;

/** Render-thread draft. Only an acknowledged reload replaces the playing book. */
final class AtlasEditor {
    private final FieldAtlas a;
    private final LiveProgressStore store;
    final String pack;
    private final boolean mp,offline;
    private final Camera initial;
    private EditSession session;
    private Book preview;
    private String chapter, status="", error="", token="", transfer, inventoryChapter;
    private Runnable pending;
    private final long generation;
    private long sentAt;
    private long revision;
    private final Set<String> selection=new LinkedHashSet<>();
    private String source,kind="",id="",drag="";
    private boolean remove,activity,loading;
    private float grid=.5f,anchorX,anchorY,startX,startY,menuX,menuY,worldX,worldY,scroll,logScroll;
    private List<String> menu=List.of(),log=List.of();
    private String username="";
    private Map<String,Object> form;
    private EditorInspector inspector;

    AtlasEditor(FieldAtlas atlas,LiveProgressStore store) {
        this(atlas,store,atlas.currentPack(),null);
    }
    AtlasEditor(FieldAtlas atlas,LiveProgressStore store,String id,Map<String,Object> imported) {
        this(atlas,store,id,imported,null);
    }
    AtlasEditor(FieldAtlas atlas,LiveProgressStore store,String id,Map<String,Object> imported,LiveProgressStore.Draft draft) {
        a=atlas; this.store=store; initial=a.camera.position(); pack=id;
        chapter=imported==null?a.chapter.id():(String)rows(imported,"chapters").getFirst().get("id");
        preview=a.book; revision=store.packRevision(); generation=store.generation();
        mp=a.multiplayer; offline=a.menuEdit();
        var data=imported==null?store.document(pack):imported;
        if (draft!=null) loaded(draft);
        else {
            session=new EditSession(data);
            try { preview=store.validate(pack,data); } catch (Exception problem) { fail(problem); }
        }
        if (imported!=null && draft==null && !offline) {
            session.unsaved();
            if (mp) status=ui("SaveFirst");
            else { pending=session.beginSave(); status=ui("Pending"); }
        }
        if (!offline && a.items.isEmpty()) store.action("local_editor_catalog","");
        a.fit=true;
    }
    private void loaded(LiveProgressStore.Draft draft) {
        preview=draft.preview(); session=new EditSession(draft.data());
        revision=draft.revision(); token=draft.token(); status=ui("Loaded"); resetSelection();
    }
    private void fail(Exception ex) { status=error=Objects.toString(ex.getMessage(),ex.getClass().getSimpleName()); }
    private String ui(String name) { return a.ui("Editor"+name); }
    boolean allowed() {
        return generation==store.generation() && mp==a.multiplayer && (offline?a.menuEdit():a.inGame && store.canEdit());
    }
    Map<String,Object> draft() { return session.draft(); }
    boolean busy() { return pending!=null || loading || inventoryChapter!=null; }
    boolean dirty() { return session.dirty(); }
    private boolean disabled(String action) {
        return offline && switch(action) {
            case "Generate","Complete","Reset","Log","Publish","Grant","Revoke","Inspect","Load","Replace" -> true;
            default -> false;
        };
    }
    boolean modal() { return inspector!=null || activity || !menu.isEmpty(); }
    void type(int cp) {
        if (inspector!=null) inspector.type(cp);
        else if (activity && username.length()<64) username+=Character.toString(cp);
    }
    void enter() { if (inspector!=null) inspector.enter(); }
    void backspace() {
        if (inspector!=null) inspector.backspace();
        else if (activity && !username.isEmpty()) username=username.substring(0,username.offsetByCodePoints(username.length(),-1));
    }
    void escape() {
        if (inspector!=null) { if (!inspector.escape()) inspector=null; }
        else if (activity) activity=false;
        else if (!menu.isEmpty()) menu=List.of();
        else if (source!=null || !drag.isEmpty()) { source=null; drag=status=""; }
        else run("Exit");
    }
    void key(char key,boolean ctrl,boolean shift,boolean alt) {
        if (!allowed() || !offline && !store.ready()) return;
        if (inspector!=null) {
            if (ctrl && key=='V') inspector.paste(Objects.toString(ImGui.getClipboardText(),""));
            return;
        }
        if (modal() || !drag.isEmpty()) return;
        if (ctrl && key=='V') {
            worldX=snapped(a.camera.screenToWorldX(ImGui.getMousePosX(),a.cx));
            worldY=snapped(a.camera.screenToWorldY(ImGui.getMousePosY(),a.cy));
        }
        if (key=='C' || !ctrl && key=='R') {
            if (selection.isEmpty()) return;
            id=selection.iterator().next(); kind="quest";
        }
        run(switch (key) {
            case 'Z' -> "Undo"; case 'Y' -> "Redo"; case 'S' -> "Save";
            case 'V' -> alt?"Link":shift?"Detached":"Paste";
            case 'C' -> ctrl?"Copy":"Complete"; case 'R' -> "Reset";
            default -> "";
        });
    }

    @SuppressWarnings("unchecked")
    void reply(LiveProgressStore.Reply message) {
        String text=message.data();
        try {
            switch (message.type()) {
                case "editor_catalog" -> {
                    var data=MiniJson.parseObject(text);
                    a.items=(Map<String,String>)data.get("items"); a.perks=(List<String>)data.get("perks");
                }
                case "editor_here" -> {
                    String[] xyz=text.split(":");
                    if (inspector!=null) inspector.here(Integer.parseInt(xyz[0]),Integer.parseInt(xyz[1]),Integer.parseInt(xyz[2]));
                }
                case "editor_inventory" -> {
                    if (inventoryChapter==null) return;
                    var data=session.draft(); var target=find(data,"chapters",inventoryChapter); inventoryChapter=null;
                    var inventory=new TreeMap<String,String>();
                    MiniJson.parseObject(text).forEach((key,value)->inventory.put(key,(String)value));
                    generate(data,target,inventory,worldX,worldY); apply(data); a.fit=true;
                    status=ui("Generate")+": "+inventory.size();
                }
                case "editor_log" -> { log=text.lines().toList(); logScroll=0; activity=true; }
                case "editor_result" -> { status=text; loading=false; inventoryChapter=null; }
                case "editor_save_error" -> {
                    if (pending!=null && text.startsWith(transfer+":")) { pending=null; status=text.substring(transfer.length()+1); }
                }
                case "editor_reload_failed" -> { pending=null; status=text; }
                case "editor_client_reload_failed" -> { pending=null; status=ui("ReloadFailed"); }
                case "editor_saved", "editor_reloaded" -> {
                    String[] info=text.split(":",4);
                    if (pending==null || !pack.equals(info[0])) return;
                    if (mp && (info.length!=4 || !info[3].equals(transfer) || !info[1].equals(Long.toString(revision)))) return;
                    pending.run(); pending=null;
                    token=mp?info[2]:"";
                    if (!mp) revision=store.packRevision();
                    status=ui(session.dirty()?"SaveFirst":"Saved");
                }
                case "editor_draft" -> {
                    if (!loading || !text.startsWith(pack+":")) return;
                    loading=false;
                    loaded(store.readDraft(pack,text));
                }
                case "pack_published" -> {
                    pending=null; token="";
                    if (!session.dirty() && inspector==null && store.hasPack(pack)) {
                        var data=store.document(pack); preview=store.validate(pack,data);
                        revision=store.packRevision(); session=new EditSession(data); resetSelection(); status=ui("Published");
                    } else status=ui("Conflict");
                }
            }
        } catch (Exception ex) { fail(ex); }
    }
    private void apply(Map<String,Object> data) throws IOException {
        Book next=store.validate(pack,data);
        session.apply(data); preview=next; error=status="";
    }
    void pasteCode(String text) throws IOException {
        if (!allowed() || busy()) throw new IOException(ui("Conflict"));
        apply(PackTransfer.paste(session.draft(),chapter,text,preview)); resetSelection(); a.fit=true;
        status=ui("Imported");
    }
    private void save(String action) throws IOException {
        if (pending!=null && !action.equals("Export")) return;
        var data=session.draft(); store.validate(pack,data);
        if (action.equals("Export")) {
            PackWriter.export(store.cache(),pack,data);
            status=ui("Export")+": KnoxQuest/exports/"+pack; return;
        }
        if (!offline && !store.ready() || mp && revision!=store.packRevision()) { status=ui("Conflict"); return; }
        String json=mp?session.wireJson():"";
        if (mp && json.length()>LiveProgressStore.MAX_PACK_UNITS) throw new IOException(ui("Limit"));
        if (action.equals("Validate")) {
            status=ui("Valid");
            if (mp) store.action("editor_validate",pack+":"+revision+":"+json);
            return;
        }
        if (mp) {
            transfer=UUID.randomUUID().toString();
            store.action("editor_save_draft",pack+":"+revision+":"+transfer+":"+json);
        }
        else {
            if (!store.hasPack(pack)) { open("","","SaveCopy","ExportZip","Cancel"); return; }
            Path packs=store.directory(pack).getParent();
            if (offline && packs.equals(a.book.root().resolve("media/data/packs")) || !PackWriter.writable(store.cache(),store.directory(pack))) {
                status=ui("ReadOnly"); open("","","SaveCopy","ExportZip","Cancel"); return;
            }
            if (offline) {
                if (!store.saveMenu(pack,data)) throw new IOException(ui("RolledBack"));
                session.beginSave().run(); status=ui("Saved"); return;
            }
            store.saveLocal(packs,pack,data);
        }
        sentAt=System.nanoTime(); pending=session.beginSave(); token=""; status=ui("Pending");
    }
    private void resetSelection() { selection.clear(); source=null; drag=""; id=""; }
    private void open(String what,String target,String... entries) {
        menuX=a.mx; menuY=a.my; menu=List.of(entries); kind=what; id=target;
        a.click=false; a.context=false;
    }
    private void inspect(String type,Map<String,Object> data,Map<String,Object> target) {
        form=data; error=""; inspector=new EditorInspector(a,data,type,target);
    }
    private void run(String action) {
        if (!allowed() || (inventoryChapter!=null || loading) && !action.equals("ExportZip")
                || pending!=null && (action.equals("Load") || action.equals("Exit"))) return;
        menu=List.of(); error="";
        if (disabled(action)) { status=ui("WorldOnly"); return; }
        try {
            switch (action) {
                case "Exit" -> {
                    if (session.dirty()) open("","","Discard","Cancel"); else run("Discard");
                }
                case "Discard" -> { a.editor=null; a.startTravel(); a.camera.approach(initial,1); a.fit=false; }
                case "SaveCopy","NewPack","Packs" -> {
                    if (busy() || dirty() && !action.equals("SaveCopy")) { status=ui("SaveFirst"); return; }
                    a.packs=new PackDialog(a,store,action.equals("SaveCopy"));
                    if (action.equals("NewPack")) a.packs.create=true;
                }
                case "Save","Validate","Export" -> save(action);
                case "Transfer" -> {
                    if (busy()) return;
                    a.packs=new PackDialog(a,store,false); a.packs.transfer();
                }
                case "ExportZip" -> PackDialog.export(a,store,session.draft(),false);
                case "Code" -> {
                    String code;
                    try { code=PackTransfer.share(session.draft(),kind,id); }
                    catch (PackTransfer.ShareTooLargeException large) { code=null; }
                    if (code==null || code.length()>=org.lwjgl.system.MemoryStack.stackGet().getPointer()) {
                        status=ui("CodeTooLarge"); open("","","ExportZip","Cancel"); return;
                    }
                    KnoxQuestOverlay.copyText(code); a.toast(ui("Copied"));
                }
                case "Publish" -> {
                    if (!token.isEmpty() && !session.dirty() && store.ready() && revision==store.packRevision()) {
                        store.action("editor_publish",pack+":"+revision+":"+token); status=ui("Pending");
                    } else status=ui("SaveFirst");
                }
                case "Load" -> {
                    if (session.dirty()) open("","","Replace","Cancel"); else run("Replace");
                }
                case "Replace" -> { store.action("editor_load_draft",pack); loading=true; sentAt=System.nanoTime(); status=ui("Pending"); }
                case "Log" -> { store.action("editor_activity_log",""); activity=true; }
                case "Undo","Redo" -> {
                    if (action.equals("Undo")?session.undo():session.redo()) {
                        preview=store.validate(pack,session.draft()); resetSelection(); status=ui(action);
                    }
                }
                case "Generate" -> { inventoryChapter=chapter; store.action("local_editor_inventory",""); }
                case "AddDep","RemoveDep" -> { source=id; remove=action.equals("RemoveDep"); status=ui(action)+": "+id+" >"; }
                case "CopyId" -> { ImGui.setClipboardText(id); status=id; }
                case "Complete","Reset" -> {
                    if (revision!=store.packRevision() || !store.ready()) status=ui("Conflict");
                    else store.action(action.equals("Reset")?"editor_reset":"editor_complete",id);
                }
                case "","Cancel" -> {}
                default -> change(action);
            }
        } catch (Exception ex) { fail(ex); }
    }
    private void change(String action) throws IOException {
        var data=session.draft(); var ch=find(data,"chapters",chapter);
        switch (action) {
            case "Tables","Emergency" -> { inspect(action.toLowerCase(Locale.ROOT),data,null); return; }
            case "Copy" -> { session.copyQuest(ch,id); status=ui("Copy")+": "+id; return; }
            case "Duplicate","Paste","Detached","Link" -> {
                if (action.equals("Duplicate")) { session.copyQuest(ch,id); worldX+=1.5f; }
                String added=session.paste(data,ch,worldX,worldY,action.equals("Detached"),action.equals("Link"),preview);
                apply(data); selection.clear(); selection.add(added); return;
            }
            case "NewQuest","Header","Zone","NewGroup","NewChapter" -> {
                String type=switch(action) {
                    case "NewQuest" -> "quest"; case "Header" -> "label"; case "Zone" -> "zone";
                    case "NewGroup" -> "group"; default -> "chapter";
                };
                if (type.equals("quest")) { inspect(type,data,addQuest(data,ch,worldX,worldY)); return; }
                var target=new LinkedHashMap<String,Object>(); String key=fresh(data,type);
                target.put("id",key);
                String locale=sourceLanguage(data);
                lang(data,locale).put(key+"_title",preview.tr("IGUI_KnoxQuest_EditorDefault_"+type,locale));
                if (type.equals("chapter") || type.equals("group")) {
                    target.put("icon",ch.get("icon")); target.put("titleKey",key+"_title");
                    var list=rows(data,type+"s");
                    target.put("order",list.stream().mapToInt(AtlasEditor::order).max().orElse(0)+1); list.add(target);
                    if (type.equals("chapter")) {
                        target.put("groupId",id); addQuest(data,target,0,0);
                    }
                } else {
                    target.put("x",worldX); target.put("y",worldY);
                    if (type.equals("zone")) {
                        target.putAll(Map.of("labelKey",key+"_title","tintHex","#96AEC6","w",3,"h",2)); rows(ch,"zones").add(target);
                    } else { target.put("textKey",key+"_title"); rows(ch,"canvasLabels").add(target); }
                }
                inspect(type,data,target); return;
            }
            case "Properties" -> {
                var target=switch(kind) {
                    case "chapter","group" -> find(data,kind+"s",id);
                    case "zone" -> find(ch,"zones",id); case "label" -> find(ch,"canvasLabels",id);
                    default -> find(ch,"quests",id);
                };
                inspect(kind,data,target); return;
            }
            case "Up","Down" -> {
                var list=new ArrayList<>(rows(data,kind+"s"));
                var target=find(data,kind+"s",id);
                if (kind.equals("chapter")) list.removeIf(m->!target.get("groupId").equals(m.get("groupId")));
                list.sort(Comparator.comparingInt(AtlasEditor::order).thenComparing(m->(String)m.get("id")));
                int i=list.indexOf(target), j=i+(action.equals("Up")?-1:1);
                if (j<0 || j>=list.size()) return;
                Collections.swap(list,i,j);
                for (i=0;i<list.size();i++) list.get(i).put("order",i);
            }
            case "Delete" -> {
                switch (kind) {
                    case "group" -> {
                        if (rows(data,"chapters").stream().anyMatch(c->id.equals(c.get("groupId")))) throw new IllegalArgumentException(ui("NotEmpty"));
                        rows(data,"groups").remove(find(data,"groups",id));
                    }
                    case "chapter" -> {
                        var target=find(data,"chapters",id);
                        for (var q:List.copyOf(rows(target,"quests"))) deleteQuest(data,(String)q.get("id"));
                        rows(data,"chapters").remove(target);
                    }
                    case "label" -> rows(ch,"canvasLabels").remove(find(ch,"canvasLabels",id));
                    case "zone" -> rows(ch,"zones").remove(find(ch,"zones",id));
                    case "link" -> rows(ch,"quest_links").removeIf(q->id.equals(q.get("questId")));
                    default -> deleteQuest(data,id);
                }
                resetSelection();
            }
            default -> throw new IllegalArgumentException(action);
        }
        apply(data);
    }
    private static int order(Map<String,Object> m) { return ((Number)m.getOrDefault("order",0)).intValue(); }
    private LinkedHashMap<String,Object> addQuest(Map<String,Object> data,Map<String,Object> ch,float x,float y) {
        String key=fresh(data,"quest");
        var q=new LinkedHashMap<String,Object>();
        q.putAll(Map.of("id",key,"titleKey",key+"_title","descKey",key+"_desc","icon",ch.get("icon"),"x",x,"y",y));
        rows(q,"tasks").add(new LinkedHashMap<>(Map.of("id","step","type","CHECKMARK")));
        String locale=sourceLanguage(data);
        lang(data,locale).put(key+"_title",preview.tr("IGUI_KnoxQuest_EditorDefault_quest",locale));
        lang(data,locale).put(key+"_desc",preview.tr("IGUI_KnoxQuest_EditorConfirm",locale));
        rows(ch,"quests").add(q); return q;
    }

    void draw() {
        if (mp && (pending!=null || loading) && System.nanoTime()-sentAt>35_000_000_000L) {
            pending=null; loading=false; status=ui("Timeout");
        }
        if (!offline && !store.ready()) {
            a.box(0,0,a.w,a.h,a.panel,a.rim);
            float x=(a.w-640)/2,y=a.h/2;
            a.text(x,y-70,a.ink,a.shorten(ui("Recovery"),640));
            var errors=store.getSnapshot().errors();
            if (!errors.isEmpty()) a.small(x,y-38,a.sub,a.shorten(a.label,errors.getFirst(),640));
            if (!menu.contains("Discard")) menu=List.of();
            a.blocked=!menu.isEmpty();
            if (a.button(x,y,214,36,ui("ExportZip"),false,true)) run("ExportZip");
            if (a.button(x+224,y,195,36,a.ui("Reload")+"  Ctrl+R",false,true)) store.retryCatalog();
            if (a.button(x+429,y,211,36,ui("Exit"),false,!busy())) run("Exit");
            if (!status.isEmpty()) a.small(x,y+52,a.sub,a.shorten(a.label,status,640));
            a.blocked=false;
            if (!menu.isEmpty()) popup();
            return;
        }
        a.book=preview;
        a.chapter=preview.chapters().stream().filter(c->c.id().equals(chapter)).findFirst().orElseGet(()->{
            var groups=new HashSet<String>();
            for (var group:preview.groups()) if (group.packId().equals(pack)) groups.add(group.id());
            return preview.chapters().stream().filter(c->groups.contains(c.groupId())).findFirst().orElseThrow();
        });
        chapter=a.chapter.id(); a.left=276; a.cx=(a.left+a.right)/2; a.cy=a.h/2+15;
        a.blocked=modal() || loading || a.my<54 || a.mx<a.left || a.mx>=a.right || a.my>a.h-42 && a.mx<a.right-230;
        a.d.pushClipRect(a.left,54,a.right,a.h,true);
        a.graph(); a.d.popClipRect();
        a.blocked=modal(); sidebar(); toolbar();
        a.blocked=false;
        if (inspector!=null) {
            int result=inspector.draw(error);
            if (result<0) inspector=null;
            else if (result>0) try { apply(form); inspector=null; } catch (Exception ex) { fail(ex); }
        } else if (activity) activity();
        else if (!menu.isEmpty()) popup();
    }
    private void sidebar() {
        float bottom=a.h-146, top=52;
        a.box(0,0,a.left,a.h,a.panel,a.rim);
        a.write(a.display,15,12,a.brass,a.shorten(a.display,ui("Mode")+(session.dirty()?" *":""),a.left-24));
        boolean inside=a.hit(0,top,a.left,bottom-top);
        if (inside) scroll=max(0,scroll-a.wheel*44);
        a.d.pushClipRect(1,top,a.left-1,bottom,true);
        float y=top-scroll;
        for (var group:preview.groups()) if (group.packId().equals(pack)) {
            a.d.addRectFilled(1,y,a.left-1,y+34,a.bg);
            a.write(a.bold,12,y+7,a.ink,a.shorten(a.bold,a.tr(group.titleKey()),a.left-61));
            if (inside && a.context && a.hit(0,y,a.left,34)) open("group",group.id(),"Properties","Up","Down","Delete");
            if (a.button(a.left-39,y+3,30,28,"+",false,inside)) { id=group.id(); run("NewChapter"); }
            y+=34;
            for (var c:preview.chapters()) if (c.groupId().equals(group.id())) {
                boolean hot=inside && a.hit(0,y,a.left,32), current=chapter.equals(c.id());
                if (hot || current) a.d.addRectFilled(1,y,a.left-1,y+32,a.card);
                a.icon(c.icon(),22,y+16,20,255);
                a.small(42,y+8,current?a.brass:a.ink,a.shorten(a.label,a.tr(c.titleKey()),a.left-51));
                if (hot && a.context) open("chapter",c.id(),"Properties","Code","Up","Down","Delete");
                if (a.pressed(hot)) { chapter=c.id(); selection.clear(); a.fit=true; }
                y+=32;
            }
        }
        a.d.popClipRect(); float limit=max(0,y+scroll-bottom); scroll=min(scroll,limit);
        a.scrollbar(a.left-5,top,bottom-top,scroll,limit);
        for (String name:List.of("NewGroup","Tables","Emergency","NewPack")) {
            if (a.button(9,bottom+4,a.left-18,30,(name.equals("NewGroup")?"+  ":"")+ui(name),false,true)) run(name);
            bottom+=35;
        }
    }
    private void toolbar() {
        a.box(a.left,0,a.right-a.left,54,a.panel,a.rim);
        a.box(a.right,0,a.w-a.right,a.h,a.panel,a.rim);
        float x=a.left+9;
        var actions=mp || offline?List.of("Undo","Redo","Validate","Save","Publish","Log","More"):List.of("Undo","Redo","Validate","Save","Log","More");
        float spare=a.right-x-83,labels=0;
        for (String name:actions) labels+=a.width(name.equals("Save") && session.dirty()?a.bold:a.font,ui(name));
        float padding=min(27,(spare-labels)/actions.size());
        for (String name:actions) {
            boolean active=name.equals("Save") && session.dirty();
            String text=ui(name); float width=padding<13?spare/(actions.size()-actions.indexOf(name)):a.width(active?a.bold:a.font,text)+padding;
            boolean enabled=!disabled(name) && !loading && (pending==null || !name.equals("Save")) && (!name.equals("Publish") || !token.isEmpty() && !session.dirty());
            if (disabled(name) && a.hit(x,10,width-5,34)) a.worldHint();
            if (a.button(x,10,width-5,34,text,active,enabled)) {
                if (name.equals("More")) {
                    if (mp) open("","","Load","Packs","Transfer","SaveCopy","Export","Exit");
                    else if (offline) open("","","Packs","Transfer","SaveCopy","Export","Grant","Revoke","Inspect","Exit");
                    else open("","","Packs","Transfer","SaveCopy","Export","Exit");
                }
                else run(name);
            }
            x+=width; spare-=width;
        }
        if (a.button(a.right-75,10,66,34,String.valueOf(grid),false,true)) grid=grid==.5f?.25f:.5f;
        if (offline) {
            String notice=ui("Offline");
            if (a.width(a.label,notice)<spare) a.small(x+6,19,a.sub,notice);
            else { a.box(a.left+9,60,a.width(a.label,notice)+20,28,a.panel,a.rim); a.small(a.left+19,66,a.sub,notice); }
        }
        if (a.tool(a.right,a.h-82,38,"Edit",true,true) || a.tool(a.right,a.h-42,38,"Close",false,true)) run("Exit");
        float width=a.right-239-a.left;
        a.box(a.left+9,a.h-45,width-5,33,a.panel,a.rim);
        String hint=pack+"  /  r"+revision+"    "+(status.isEmpty()?ui("Hint"):status);
        a.small(a.left+19,a.h-37,status.isEmpty()?a.sub:a.brass,a.shorten(a.label,hint,width-23));
    }
    private void popup() {
        float width=min(382,a.w-16),height=menu.size()*34+8;
        float x=max(4,min(menuX,a.w-width-5)),y=max(4,min(menuY,a.h-height-5));
        if (kind.equals("quest")) {
            float gap=themeRadius()+15;
            x=menuX+gap+width<a.w-40?menuX+gap:max(4,menuX-width-gap);
            y=Math.clamp(menuY-height/2,55f,max(55f,a.h-height-50));
        }
        a.box(x,y,width,height,a.panel,a.rim);
        for (String name:menu) {
            boolean hot=a.hit(x+4,y+4,width-8,34);
            boolean disabled=disabled(name);
            if (hot && disabled) a.worldHint();
            else if (hot) a.d.addRectFilled(x+4,y+4,x+width-4,y+38,a.card);
            String shortcut=switch(name) {
                case "Paste" -> "Ctrl+V"; case "Detached" -> "Ctrl+Shift+V"; case "Link" -> "Ctrl+Alt+V";
                case "Copy" -> "Ctrl+C"; case "Complete" -> "Alt+C"; case "Reset" -> "Alt+R"; default -> "";
            };
            float span=a.width(a.label,shortcut);
            a.text(x+15,y+11,disabled?a.muted:hot?a.brass:a.ink,a.shorten(ui(name),width-42-span));
            a.small(x+width-span-15,y+13,a.sub,shortcut);
            if (a.pressed(hot)) { if (!disabled) run(name); return; }
            y+=34;
        }
        if (a.click || a.context) { menu=List.of(); a.click=false; }
    }
    private float themeRadius() {
        for (var n:a.chapter.nodes()) if (n.quest().id().equals(id)) return a.radius(n);
        return 0;
    }
    private void activity() {
        float width=min(850,a.w-32),height=min(590,a.h-32),x=(a.w-width)/2,y=(a.h-height)/2;
        a.box(x,y,width,height,a.panel,a.rim);
        a.write(a.display,x+16,y+11,a.ink,ui("Log"));
        if (a.tool(x+width-46,y+6,36,"Close",false,true)) activity=false;
        float top=y+55,body=height-158,limit=max(0,log.size()*24-body);
        logScroll=Math.clamp(logScroll-a.wheel*48,0f,limit);
        a.d.pushClipRect(x+12,top,x+width-12,top+body,true);
        float row=top-logScroll;
        for (String line:log) { if (row+24>=top && row<top+body) a.small(x+18,row,a.ink,a.shorten(a.label,line,width-42)); row+=24; }
        a.d.popClipRect(); a.scrollbar(x+width-10,top,body,logScroll,limit);
        y+=height-86; x+=16;
        a.box(x,y,220,35,a.well,a.brass); a.text(x+9,y+7,a.ink,username.isEmpty()?ui("User"):a.shorten(username,196)+"|");
        float bx=x+228;
        for (String op:List.of("Inspect","Grant","Revoke")) {
            if (!op.equals("Inspect") && !store.admin()) continue;
            if (a.button(bx,y,191,35,ui(op),false,!username.isBlank())) {
                store.action(switch(op) {case "Grant" -> "editor_grant_role"; case "Revoke" -> "editor_revoke_role"; default -> "editor_inspect_player";},username.strip());
            }
            bx+=197;
        }
        a.small(x,y+47,a.sub,a.shorten(a.label,status,width-32));
    }

    private void atCursor() {
        worldX=snapped(a.camera.screenToWorldX(a.mx,a.cx)); worldY=snapped(a.camera.screenToWorldY(a.my,a.cy));
    }
    private float snapped(float value) { return ImGui.getIO().getKeyShift()?value:round(value/grid)*grid; }
    private void connect(String target) throws IOException {
        var data=session.draft(); var ch=find(data,"chapters",chapter); var q=find(ch,"quests",target);
        var updated=new ArrayList<String>();
        for (Object dep:(List<?>)q.getOrDefault("dependencies",List.of())) updated.add((String)dep);
        if (remove) updated.remove(source); else if (!updated.contains(source)) updated.add(source);
        q.put("dependencies",updated); trimThreshold(q,updated); apply(data);
    }
    void canvas(Node node,boolean inside) {
        float step=GraphCamera.WORLD_UNIT_PX*a.camera.getZoom()*grid;
        while (step<14) step*=2;
        int tint=withAlpha(a.rim,39);
        for (float x=a.left+(a.sx(0)-a.left)%step;x<a.right;x+=step) a.d.addLine(x,54,x,a.h,tint);
        for (float y=a.sy(0)%step;y<a.h;y+=step) a.d.addLine(a.left,y,a.right,y,tint);
        String hit=node==null?"":node.link()?"link":"quest", target=node==null?"":node.quest().id();
        for (var z:a.chapter.zones()) {
            float x=a.sx(z.x()),y=a.sy(z.y()),end=a.sx(z.x()+z.w()),bottom=a.sy(z.y()+z.h());
            a.d.addRect(x,y,end,bottom,a.rim); a.box(end-6,bottom-6,13,13,a.panel,a.brass);
            a.small(x,y-22,a.sub,a.shorten(a.label,a.tr(z.labelKey()),end-x));
            if (node==null && a.hit(x,y-24,end-x,32)) { hit="zone"; target=z.id(); }
            if (node==null && a.hit(end-9,bottom-9,18,18)) { hit="resize"; target=z.id(); }
        }
        for (var edge:a.chapter.edges()) a.edge(edge);
        for (var label:a.chapter.canvasLabels()) if (a.canvasLabel(label,true) && node==null) { hit="label"; target=label.id(); }
        for (var n:a.chapter.nodes()) {
            float x=a.sx(n.x()),y=a.sy(n.y()),r=a.radius(n);
            if (GraphCamera.isNodeVisible(x,y,r+92,a.left,54,a.right,a.h)) a.drawNode(n,x,y,r,n==node || selection.contains(n.quest().id()));
        }
        if (inside && a.context) {
            atCursor();
            switch (hit) {
                case "" -> open("","","NewQuest","Paste","Detached","Link","Header","Zone","Generate");
                case "quest" -> {
                    selection.clear(); selection.add(target);
                    open(hit,target,"Properties","AddDep","RemoveDep","Duplicate","Copy","Code","CopyId","Complete","Reset","Delete");
                }
                case "link" -> open(hit,target,"CopyId","Delete");
                default -> open(hit.equals("resize")?"zone":hit,target,"Properties","Delete");
            }
        }
        if (inside && (a.pressed(true) || ImGui.isMouseClicked(2))) {
            id=target; kind=hit; startX=a.mx; startY=a.my;
            anchorX=a.camera.screenToWorldX(startX,a.cx); anchorY=a.camera.screenToWorldY(startY,a.cy);
            if (ImGui.isMouseClicked(2)) drag="pan";
            else if (source!=null && hit.equals("quest")) {
                try { connect(target); } catch (Exception ex) { fail(ex); }
                source=null;
            } else if (a.rightAlt && node!=null) run("CopyId");
            else if (ImGui.getIO().getKeyAlt() && hit.equals("quest")) run("Properties");
            else if (hit.isEmpty()) { selection.clear(); drag=ImGui.getIO().getKeyAlt()?"lasso":"pan"; }
            else {
                if (node==null || !selection.contains(target)) selection.clear();
                if (node!=null) { selection.add(target); anchorX-=node.x(); anchorY-=node.y(); }
                drag=hit;
            }
        }
        if (!drag.isEmpty()) try { gesture(); } catch (Exception ex) { fail(ex); drag=""; }
        a.zoomControls();
    }
    private void gesture() throws IOException {
        boolean down=ImGui.isMouseDown(0) || ImGui.isMouseDown(2);
        String mode=drag; if (!down) drag="";
        if (mode.equals("pan")) {
            a.startTravel(); a.camera.panByScreenDelta(a.mx-startX,a.my-startY); startX=a.mx; startY=a.my; return;
        }
        if (mode.equals("lasso")) {
            float x=min(startX,a.mx),y=min(startY,a.my),end=max(startX,a.mx),bottom=max(startY,a.my);
            a.d.addRect(x,y,end,bottom,a.brass); selection.clear();
            for (var n:a.chapter.nodes()) if (a.sx(n.x())>=x && a.sx(n.x())<=end && a.sy(n.y())>=y && a.sy(n.y())<=bottom) selection.add(n.quest().id());
            return;
        }
        if (hypot(a.mx-startX,a.my-startY)<3) return;
        float x=a.camera.screenToWorldX(a.mx,a.cx)-anchorX,y=a.camera.screenToWorldY(a.my,a.cy)-anchorY;
        var data=down?null:session.draft(); var ch=down?null:find(data,"chapters",chapter);
        if (mode.equals("label")) {
            for (var label:a.chapter.canvasLabels()) if (label.id().equals(id) && !label.lockPosition()) {
                float nx=snapped(label.x()+x),ny=snapped(label.y()+y);
                if (down) a.write(a.display,a.sx(nx),a.sy(ny),a.brass,a.tr(label.textKey()));
                else find(ch,"canvasLabels",id).putAll(Map.of("x",nx,"y",ny));
            }
        } else if (mode.equals("zone") || mode.equals("resize")) {
            for (var z:a.chapter.zones()) if (z.id().equals(id)) {
                boolean resize=mode.equals("resize");
                float nx=resize?z.x():snapped(z.x()+x),ny=resize?z.y():snapped(z.y()+y);
                float w=resize?max(grid,snapped(z.w()+x)):z.w(),h=resize?max(grid,snapped(z.h()+y)):z.h();
                if (down) a.d.addRect(a.sx(nx),a.sy(ny),a.sx(nx+w),a.sy(ny+h),a.brass);
                else find(ch,"zones",id).putAll(Map.of("x",nx,"y",ny,"w",w,"h",h));
            }
        } else {
            for (var n:a.chapter.nodes()) if (n.quest().id().equals(id)) { x=snapped(x)-n.x(); y=snapped(y)-n.y(); break; }
            for (var n:a.chapter.nodes()) if (selection.contains(n.quest().id())) {
                float nx=n.x()+x,ny=n.y()+y;
                if (down) a.drawNode(n,a.sx(nx),a.sy(ny),a.radius(n),true);
                else for (var target:rows(ch,n.link()?"quest_links":"quests")) if (n.quest().id().equals(target.get(n.link()?"questId":"id")))
                    target.putAll(Map.of("x",nx,"y",ny));
            }
        }
        if (!down) apply(data);
    }
}
