package io.github.xhthc.knoxquest.ui;

import io.github.xhthc.knoxquest.core.LiveProgressStore;
import io.github.xhthc.knoxquest.editor.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static java.lang.Math.*;

/** Local pack operations are explicit user actions, never callbacks from a server reply. */
final class PackDialog {
    private final FieldAtlas a;
    private final LiveProgressStore store;
    private final boolean offline,mp,copy;
    private final long generation;
    private final String[] fields={"","",""};
    private String error="";
    private String requested;
    private long sentAt;
    private int focus,offset;
    boolean create;
    private boolean replace;
    private boolean transfer,rename;
    private List<Path> imports=List.of();
    private Map<String,Object> conflict;

    PackDialog(FieldAtlas atlas,LiveProgressStore store,boolean copy) {
        a=atlas; this.store=store; generation=store.generation(); offline=a.menuEdit(); mp=a.multiplayer;
        this.copy=copy; create=copy;
    }
    boolean allowed() {
        return generation==store.generation() && mp==a.multiplayer && offline==a.menuEdit() && a.mayEdit(store);
    }
    private String ui(String key) { return a.ui("Editor"+key); }
    void type(int cp) {
        if ((create || rename || loadById()) && requested==null && fields[focus].length()+Character.charCount(cp)<=(focus==0?64:128)) fields[focus]+=Character.toString(cp);
    }
    void backspace() {
        String s=fields[focus];
        if ((create || rename || loadById()) && requested==null && !s.isEmpty()) fields[focus]=s.substring(0,s.offsetByCodePoints(s.length(),-1));
    }
    private boolean loadById() { return mp && store.admin() && !create && !transfer && !rename; }
    boolean reply(LiveProgressStore.Reply message) {
        if (requested==null || !loadById() || !allowed()) return false;
        if (message.type().equals("editor_result")) { requested=null; error=message.data(); return true; }
        if (!message.type().equals("editor_draft") || !message.data().startsWith(requested+":")) return false;
        try {
            if (a.editor!=null && (a.editor.dirty() || a.editor.busy())) throw new IOException(ui("SaveFirst"));
            var draft=store.readDraft(requested,message.data());
            a.editor=new AtlasEditor(a,store,requested,draft.data(),draft);
            a.packs=null; a.startTravel();
        } catch (Exception ex) { error=Objects.toString(ex.getMessage(),ui("Failed")); }
        requested=null; return true;
    }
    void enter() { if (create && !copy) focus=(focus+1)%3; }
    private void save() throws IOException {
        if (!allowed()) return;
        String id=PackWriter.id(fields[0]);
        var doc=copy?EditSession.asCopy(a.editor.draft(),id):EditSession.create(id,fields[1].strip(),fields[2].strip(),a.language,replace,ui("Default_quest"),ui("Confirm"));
        install(doc,false);
    }
    void transfer() {
        transfer=true; offset=0; error="";
        try { imports=PackTransfer.imports(store.cache()); }
        catch (IOException ex) { error=ex.getMessage(); }
    }
    static void export(FieldAtlas a,LiveProgressStore store,Map<String,Object> doc,boolean mod) throws IOException {
        var path=PackTransfer.export(store.cache(),doc,mod);
        KnoxQuestOverlay.copyText(path.toString()); a.toast(a.ui("EditorExported")+"  "+path.getFileName());
    }
    private void install(Map<String,Object> data,boolean overwrite) throws IOException {
        if (!allowed() || mp && !store.admin()) throw new IOException(ui("AdminOnly"));
        if (!copy && a.editor!=null && a.editor.dirty()) throw new IOException(ui("SaveFirst"));
        String id=PackWriter.id(((Map<?,?>)data.get("pack")).get("id"));
        store.installUser(data,overwrite);
        a.packs=null; a.startTravel(); a.editor=new AtlasEditor(a,store,id,data);
    }
    private void exchange(float x,float y,float width) throws IOException {
        if (conflict!=null) {
            a.text(x,y+24,a.ink,ui("ConflictId")+"  "+((Map<?,?>)conflict.get("pack")).get("id"));
            if (rename) {
                a.text(x,y+89,a.sub,ui("PackId"));
                a.box(x+124,y+80,width-124,36,a.well,a.brass); a.text(x+134,y+88,a.ink,a.shorten(fields[0]+"|",width-146));
                if (a.button(x,y+144,width,36,ui("Rename"),true,fields[0].matches("[a-z0-9_]{1,64}")))
                    install(EditSession.asCopy(conflict,fields[0]),false);
            } else {
                if (a.button(x,y+80,width,36,ui("Overwrite"),false,true)) install(conflict,true);
                if (a.button(x,y+130,width,36,ui("Rename"),false,true)) rename=true;
            }
            return;
        }
        String id=a.currentPack();
        a.small(x,y+6,a.sub,ui("ExportPack")+"  /  "+Objects.toString(id,""));
        float half=(width-12)/2;
        for (int i=0;i<2;i++) if (a.button(x+i*(half+12),y+31,half,35,ui(i==0?"ExportZip":"ModZip"),false,id!=null))
            export(a,store,a.editor==null?store.document(id):a.editor.draft(),i==1);
        a.rule(x,y+82,x+width);
        a.text(x,y+100,a.ink,"Zomboid/KnoxQuest/imports/*.zip");
        if (a.button(x+width-128,y+94,128,31,a.ui("Reload"),false,true)) transfer();
        int rows=4;
        offset=clamp(offset-round(a.wheel),0,max(0,imports.size()-rows));
        if (imports.isEmpty()) a.small(x,y+155,a.sub,ui("NoArchives"));
        for (int i=offset;i<min(imports.size(),offset+rows);i++) {
            float top=y+134+(i-offset)*37;
            var file=imports.get(i);
            a.text(x,top+7,a.ink,a.shorten(file.getFileName().toString(),width-154));
            if (a.button(x+width-138,top,128,32,ui("Import"),false,!mp || store.admin())) {
                if (a.editor!=null && a.editor.dirty()) throw new IOException(ui("SaveFirst"));
                var doc=PackTransfer.read(file);
                String key=PackWriter.id(((Map<?,?>)doc.get("pack")).get("id"));
                boolean owned=store.modOwned(key);
                if (owned || !mp && store.user(key) || Files.exists(PackWriter.authoringRoot(store.cache(),mp).resolve(key),LinkOption.NOFOLLOW_LINKS)) {
                    conflict=doc; rename=owned; fields[0]=""; error="";
                } else install(doc,false);
                return;
            }
        }
        if (imports.size()>rows) a.scrollbar(x+width-5,y+134,rows*37,offset*37,(imports.size()-rows)*37);
        if (a.button(x+width-385,y+325,385,36,ui("PasteCode"),false,id!=null)) {
            String text=KnoxQuestOverlay.clipboard();
            if (a.editor==null) {
                var dialog=a.packs; a.editPack(store,id); a.packs=dialog;
            }
            a.editor.pasteCode(text); a.packs=null; a.toast(ui("Imported"));
        }
    }
    void draw() {
        float width=min(630,a.w-32),height=min(450,a.h-28),x=(a.w-width)/2,y=(a.h-height)/2;
        a.d.addRectFilled(0,0,a.w,a.h,0x99090605); a.box(x,y,width,height,a.panel,a.rim);
        x+=22; width-=44;
        a.write(a.display,x,y+16,a.ink,ui(transfer?"Transfer":copy?"SaveCopy":create?"Create":"Packs"));
        a.rule(x,y+57,x+width);
        try {
            if (transfer) exchange(x,y+68,width);
            else if (create) {
                for (int i=0;i<(copy?1:3);i++) {
                    float top=y+76+i*64;
                    a.text(x,top+7,a.sub,ui(i==0?"PackId":i==1?"PackTitle":"Author")+(i==1?" ("+a.language+")":""));
                    if (a.pressed(a.hit(x+180,top,width-180,36))) focus=i;
                    a.box(x+180,top,width-180,36,a.well,focus==i?a.brass:a.rim);
                    a.text(x+190,top+8,a.ink,a.shorten(fields[i]+(focus==i?"|":""),width-198));
                }
                a.small(x+190,y+116,a.sub,"a-z   0-9   _     1–64");
                if (!copy) {
                    if (a.pressed(a.hit(x,y+271,width,32))) replace=!replace;
                    a.box(x,y+277,20,20,a.well,a.rim);
                    if (replace) a.glyph("check",x+10,y+287,a.brass);
                    a.text(x+32,y+277,a.ink,ui("ReplaceVanilla"));
                }
                boolean valid=fields[0].matches("[a-z0-9_]{1,64}") && (copy || !fields[1].isBlank() && !fields[2].isBlank());
                if (a.button(x+width-180,y+height-56,180,36,ui(copy?"Save":"Create"),true,valid)) save();
            } else {
                var list=a.book.packs();
                if (list.isEmpty() && store.hasPack("vanilla_b42")) a.text(x,y+80,a.sub,a.ui("GuideHidden"));
                if (requested!=null && System.nanoTime()-sentAt>35_000_000_000L) { requested=null; error=ui("Timeout"); }
                int rows=max(1,(int)((height-(loadById()?222:180))/41));
                offset=clamp(offset-round(a.wheel),0,max(0,list.size()-rows));
                for (int i=offset;i<min(list.size(),offset+rows);i++) {
                    var pack=list.get(i); float top=y+70+(i-offset)*41;
                    boolean hot=a.hit(x,top,width,40);
                    if (hot) a.d.addRectFilled(x,top,x+width,top+40,a.card);
                    a.text(x+8,top+10,hot?a.brass:a.ink,a.shorten(a.tr(pack.nameKey()),width-222));
                    a.small(x+width-206,top+12,a.sub,a.shorten(a.label,pack.id(),198));
                    if (a.pressed(hot) && requested==null) { a.editPack(store,pack.id()); return; }
                }
                if (loadById()) {
                    float top=y+height-143;
                    a.box(x,top,width-224,36,a.well,a.brass);
                    a.text(x+10,top+8,a.ink,a.shorten(fields[0].isEmpty()?ui("PackId")+" |":fields[0]+"|",width-244));
                    if (a.button(x+width-212,top,212,36,ui("Load"),false,requested==null && fields[0].matches("[a-z0-9_]{1,64}"))) {
                        requested=fields[0]; sentAt=System.nanoTime(); error=ui("Pending");
                        store.action("editor_load_draft",requested);
                    }
                }
                if (a.button(x+width-180,y+height-56,180,36,ui("NewPack"),true,requested==null)) create=true;
                if (a.button(x+146,y+height-56,225,36,ui("Transfer"),false,requested==null)) transfer();
            }
        } catch (Exception ex) { error=Objects.toString(ex.getMessage(),ui("Failed")); }
        a.small(x,y+height-90,a.brass,a.shorten(a.label,error,width));
        if (a.button(x,y+height-56,126,36,ui("Cancel"),false,true)) a.packs=null;
    }
}
