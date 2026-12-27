package io.github.xhthc.knoxquest.ui;

import io.github.xhthc.knoxquest.core.LiveProgressStore;
import io.github.xhthc.knoxquest.editor.*;
import java.io.IOException;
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
    private int focus,offset;
    boolean create;
    private boolean replace;

    PackDialog(FieldAtlas atlas,LiveProgressStore store,boolean copy) {
        a=atlas; this.store=store; generation=store.generation(); offline=a.menuEdit(); mp=a.multiplayer;
        this.copy=copy; create=copy;
    }
    boolean allowed() {
        return generation==store.generation() && mp==a.multiplayer && offline==a.menuEdit() && a.mayEdit(store);
    }
    private String ui(String key) { return a.ui("Editor"+key); }
    void type(int cp) {
        if (create && fields[focus].length()+Character.charCount(cp)<=(focus==0?64:128)) fields[focus]+=Character.toString(cp);
    }
    void backspace() {
        String s=fields[focus];
        if (create && !s.isEmpty()) fields[focus]=s.substring(0,s.offsetByCodePoints(s.length(),-1));
    }
    void enter() { if (create && !copy) focus=(focus+1)%3; }
    private void save() throws IOException {
        if (!allowed()) return;
        String id=PackWriter.id(fields[0]);
        var doc=copy?EditSession.asCopy(a.editor.draft(),id):EditSession.create(id,fields[1].strip(),fields[2].strip(),a.language,replace,ui("Default_quest"),ui("Confirm"));
        store.installUser(doc,false);
        a.editPack(store,id);
    }
    void draw() {
        float width=min(630,a.w-32),height=min(450,a.h-28),x=(a.w-width)/2,y=(a.h-height)/2;
        a.d.addRectFilled(0,0,a.w,a.h,0x99090605); a.box(x,y,width,height,a.panel,a.rim);
        x+=22; width-=44;
        a.write(a.display,x,y+16,a.ink,ui(copy?"SaveCopy":create?"Create":"Packs"));
        a.rule(x,y+57,x+width);
        try {
            if (create) {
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
                int rows=max(1,(int)((height-180)/41));
                offset=clamp(offset-round(a.wheel),0,max(0,list.size()-rows));
                for (int i=offset;i<min(list.size(),offset+rows);i++) {
                    var pack=list.get(i); float top=y+70+(i-offset)*41;
                    boolean hot=a.hit(x,top,width,40);
                    if (hot) a.d.addRectFilled(x,top,x+width,top+40,a.card);
                    a.text(x+8,top+10,hot?a.brass:a.ink,a.shorten(a.tr(pack.nameKey()),width-222));
                    a.small(x+width-206,top+12,a.sub,a.shorten(a.label,pack.id(),198));
                    if (a.pressed(hot)) { a.editPack(store,pack.id()); return; }
                }
                if (a.button(x+width-180,y+height-56,180,36,ui("NewPack"),true,true)) create=true;
            }
        } catch (Exception ex) { error=Objects.toString(ex.getMessage(),ui("ReloadFailed")); }
        a.small(x,y+height-90,a.brass,a.shorten(a.label,error,width));
        if (a.button(x,y+height-56,126,36,ui("Cancel"),false,true)) a.packs=null;
    }
}
