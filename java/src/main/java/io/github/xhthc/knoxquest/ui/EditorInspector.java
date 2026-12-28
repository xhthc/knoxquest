package io.github.xhthc.knoxquest.ui;

import imgui.ImFont;
import imgui.flag.ImDrawFlags;
import io.github.xhthc.knoxquest.core.Markup;
import io.github.xhthc.knoxquest.core.NodeShape;
import io.github.xhthc.knoxquest.core.QuestModel;
import io.github.xhthc.knoxquest.editor.EditSession;
import java.util.*;
import java.util.function.Consumer;
import static io.github.xhthc.knoxquest.editor.EditSession.rows;
import static java.lang.Math.*;

/** One modal edits only the caller's isolated pack copy. Apply asks the session to validate it. */
final class EditorInspector {
    private static final List<String> TABS=List.of("text","node","rules","tasks","rewards");
    private static final List<String> SHAPES=QuestModel.SHAPES.stream().sorted().toList();
    private static final Set<String> TABLE_TYPES=Set.of("CHOICE","RANDOM","ALL_TABLE","LOOT_CRATE");
    private final FieldAtlas.LanguageMenu languages;
    private final Map<String,Object> newLanguage=new HashMap<>();
    private List<String> codes;
    private String language;
    private int totalKeys;
    private final FieldAtlas a;
    private final Map<String,Object> data,target;
    private final Map<String,Object> newPreset=new HashMap<>();
    private final String kind;
    private String tab,notice="";
    private int index,outerIndex;
    private Map<String,Object> nested,confirm,location;
    private float left,right,top,bottom,x,y,end,scroll,limit,listScroll;

    EditorInspector(FieldAtlas a,Map<String,Object> data,String kind,Map<String,Object> target) {
        this.a=a; this.data=data; this.kind=kind; this.target=target;
        languages=a.new LanguageMenu();
        codes=EditSession.languages(data);
        language=codes.contains(a.language)?a.language:EditSession.sourceLanguage(data);
        countKeys();
        tab=kind.equals("quest")?"text":kind;
    }

    private String ui(String k) { return a.ui("Inspector_"+k); }
    private static String str(Map<String,Object> m,String k) { return Objects.toString(m.get(k),""); }
    @SuppressWarnings("unchecked")
    private static Map<String,Object> map(Map<String,Object> m,String k) {
        return (Map<String,Object>)m.getOrDefault(k,Map.of());
    }
    // rows() materializes absent arrays. Only explicit additions may do that.
    private static List<Map<String,Object>> list(Map<String,Object> m,String k) {
        return m.containsKey(k)?rows(m,k):List.of();
    }
    private static void set(Map<String,Object> m,String k,String value) {
        if (value.isBlank()) m.remove(k); else m.put(k,value);
    }
    private static String plain(Object value) {
        if (value instanceof List<?> values) return String.join(", ",values.stream().map(Object::toString).toList());
        if (value instanceof Number n && n.doubleValue()==n.longValue()) return Long.toString(n.longValue());
        return Objects.toString(value,"");
    }

    private enum Format { TEXT, INTEGER, DECIMAL, LIST, TABLE_ID, LANGUAGE }
    private record Input(Map<String,Object> row,String key,String lang,Format format,String initial) {
        boolean matches(Map<String,Object> m,String k,String l) { return row==m && key.equals(k) && lang.equals(l); }
        boolean multiline() { return (key.equals("descKey") || key.equals("hintKey")) && !lang.isEmpty(); }
    }
    private Input focus;
    private float focusX,focusY,focusWidth,focusHeight;
    private int firstLine,lineLimit;
    private String buffer="";
    private int caret;
    private boolean selectAll;

    boolean escape() {
        if (languages.open) languages.open=false;
        else if (pick!=null) pick=null;
        else if (focus!=null) focus=null;
        else if (confirm!=null) confirm=null;
        else if (nested!=null) back();
        else return false;
        notice="";
        return true;
    }
    void type(int cp) {
        if (Character.isValidCodePoint(cp) && !Character.isISOControl(cp) && Character.getType(cp)!=Character.SURROGATE)
            insert(Character.toString(cp));
    }
    void paste(String text) {
        if (text==null || text.isEmpty() || pick==null && focus==null) return;
        boolean multi=focus!=null && focus.multiline();
        var clean=new StringBuilder();
        text.replace("\r\n","\n").replace('\r','\n').codePoints().forEach(cp->{
            if (cp=='\n' && multi) clean.append('\n');
            else if (cp=='\n' || cp=='\t') clean.append(' ');
            else if (!Character.isISOControl(cp) && Character.getType(cp)!=Character.SURROGATE) clean.appendCodePoint(cp);
        });
        if (!clean.isEmpty()) insert(clean.toString());
    }
    private void insert(String value) {
        if (pick!=null) {
            if (query.length()+value.length()<=256) query+=value;
        } else if (focus!=null) {
            if (selectAll) { buffer=""; caret=0; selectAll=false; }
            buffer=buffer.substring(0,caret)+value+buffer.substring(caret);
            caret+=value.length(); firstLine=-1; notice="";
        }
    }
    void backspace() {
        if (pick!=null) {
            if (!query.isEmpty()) query=query.substring(0,query.offsetByCodePoints(query.length(),-1));
        } else if (focus!=null) {
            if (selectAll) insert("");
            else if (caret>0) {
                int start=buffer.offsetByCodePoints(caret,-1);
                buffer=buffer.substring(0,start)+buffer.substring(caret); caret=start; firstLine=-1;
            }
        }
    }
    void enter() {
        if (pick!=null) {
            filter();
            if (!matches.isEmpty()) choose(matches.getFirst());
        } else if (focus!=null && focus.multiline()) insert("\n");
        else commit();
    }
    void here(int x,int y,int z) {
        if (location==null) return;
        location.put("x",x); location.put("y",y);
        if (!"MAP_REVEAL".equals(location.get("type"))) location.put("z",z);
        location=null;
    }

    private boolean commit() {
        if (focus==null) return true;
        var m=focus.row;
        String k=focus.key, value=buffer.strip();
        try {
            if (!buffer.equals(focus.initial)) {
                if (focus.format==Format.LANGUAGE) {
                    EditSession.addLanguage(data,value);
                    codes=EditSession.languages(data); language=value;
                } else if (!focus.lang.isEmpty()) translate(m,k,focus.lang,buffer);
                else if (focus.format==Format.TABLE_ID) {
                    if (!value.matches("[a-z0-9_]{1,64}") || list(data,"tables").stream().anyMatch(t->t!=m && value.equals(t.get("id"))))
                        throw new IllegalArgumentException();
                    for (var reward:references(str(m,k))) reward.put("tableId",value);
                    m.put(k,value);
                } else if (value.isEmpty()) m.remove(k);
                else switch (focus.format) {
                    case INTEGER -> m.put(k,Integer.parseInt(value));
                    case DECIMAL -> {
                        double n=Double.parseDouble(value.replace(',','.'));
                        if (!Double.isFinite(n)) throw new IllegalArgumentException();
                        m.put(k,n);
                    }
                    case LIST -> {
                        var entries=new ArrayList<String>();
                        for (String part:value.split(",",-1)) {
                            if (part.isBlank() || entries.contains(part.strip())) throw new IllegalArgumentException();
                            entries.add(part.strip());
                        }
                        m.put(k,entries);
                    }
                    default -> m.put(k,value);
                }
            }
        } catch (IllegalArgumentException ex) { notice=ui(focus.format==Format.LANGUAGE?"InvalidLanguage":"Invalid"); return false; }
        focus=null; notice="";
        return true;
    }

    private String localized(Map<String,Object> m,String k,String lang) {
        if (focus!=null && focus.matches(m,k,lang)) return buffer;
        String key=str(m,k);
        if (key.isEmpty()) return "";
        if (hasTranslation(key)) return str(map(data,lang),key);
        return a.book.strings().getOrDefault(lang,Map.of()).getOrDefault(key,"");
    }
    private String name(Map<String,Object> m,String k) {
        String result=localized(m,k,language);
        if (!result.isBlank()) return result;
        String primary=str(map(data,"pack"),"defaultLanguage");
        if (codes.contains(primary)) result=localized(m,k,primary);
        if (result.isBlank()) result=localized(m,k,"EN");
        for (String code:codes) if (result.isBlank()) result=localized(m,k,code);
        return result;
    }
    private boolean hasTranslation(String key) {
        for (String code:codes) if (map(data,code).containsKey(key)) return true;
        return false;
    }
    private void countKeys() {
        var keys=new HashSet<String>();
        for (String code:codes) keys.addAll(map(data,code).keySet());
        totalKeys=keys.size();
    }
    private static int uses(Object obj,String key) {
        int n=0;
        if (obj instanceof Map<?,?> m) for (var e:m.entrySet()) {
            if (e.getKey().toString().endsWith("Key") && key.equals(e.getValue())) n++;
            else n+=uses(e.getValue(),key);
        } else if (obj instanceof List<?> l) for (Object v:l) n+=uses(v,key);
        return n;
    }
    private void translate(Map<String,Object> m,String k,String lang,String value) {
        String key=str(m,k);
        var values=new HashMap<String,String>();
        for (String code:codes) values.put(code,code.equals(lang)?value:localized(m,k,code));
        // Labels, table names and quest titles can share a key. Detach just this reference on edit.
        if (key.isEmpty() || !hasTranslation(key) || uses(data,key)>1) {
            String base="KQ_"+kind+"_"+(target==null || m==target?"":str(target,"id")+"_")+str(m,"id")+"_"+k;
            key=base;
            for (int i=2;hasTranslation(key) || a.book.fallback().containsKey(key) || uses(data,key)>0;i++) key=base+"_"+i;
        }
        for (String code:codes) set(map(data,code),key,values.get(code));
        if (hasTranslation(key)) m.put(k,key); else m.remove(k);
        countKeys();
    }

    int draw(String error) {
        boolean wasBlocked=a.blocked;
        a.blocked=false;
        try {
            float w=min(a.w-32,kind.equals("quest") || target==null || pick!=null?1000:780);
            float h=min(a.h-32,760);
            left=round((a.w-w)/2)+20; right=left+w-40;
            float header=round((a.h-h)/2);
            bottom=header+h-66;
            a.d.addRectFilled(0,0,a.w,a.h,0x99000000);
            a.box(left-20,header,w,h,a.panel,a.rim);
            if (pick!=null) { picker(header); return 0; }
            if (a.button(right-258,bottom+14,120,36,ui("Cancel"),false,true)) return -1;
            boolean inField=focus!=null && a.hit(focusX,focusY,focusWidth,focusHeight);
            if (inField && focus.multiline() && a.wheel!=0 && lineLimit>0) {
                firstLine=clamp(firstLine-round(a.wheel),0,lineLimit); a.wheel=0;
            }
            if (a.click && !inField) {
                notice="";
                if (!commit()) a.click=false;
            }
            String title=ui(kind);
            a.write(a.display,left,header+16,a.ink,title);
            float sx=left+a.width(a.display,title)+18;
            boolean icon=target!=null && !kind.equals("label") && !kind.equals("zone");
            if (target!=null) a.small(sx,header+22,a.sub,a.shorten(a.label,str(target,"id"),right-sx-(icon?194:0)));
            if (icon) {
                slot(str(target,"icon"),right-178,header+10,38);
                if (a.button(right-132,header+12,132,34,ui("icon"),false,!a.items.isEmpty()) || a.pressed(a.hit(right-178,header+10,38,38)))
                    openItemPicker();
            }
            top=header+60;
            if (kind.equals("quest")) {
                float step=(right-left+6)/TABS.size();
                for (int i=0;i<TABS.size();i++) {
                    String page=TABS.get(i);
                    String count=i<3?"":"  "+list(target,page).size();
                    if (a.button(left+i*step,top,step-6,34,ui(page)+count,page.equals(tab),true)) {
                        tab=page; nested=null; select(0); listScroll=0;
                    }
                }
                top+=46;
            } else a.rule(left,top-6,right);
            if (!tab.equals("node") && !tab.equals("rules")) {
                languageRow(); top+=43;
            }
            if (nested!=null) {
                if (a.button(left,top,122,32,a.ui("Back"),false,true)) { back(); return 0; }
                a.write(a.bold,left+138,top+6,a.ink,a.shorten(a.bold,ui(tab.equals("tables")?"entries":"bonusRewards")+"   /   "+str(nested,"id"),right-left-140));
                top+=42;
            }
            x=left; end=right;
            switch (tab) {
                case "tasks","rewards","tables","emergency" -> collection();
                default -> form(target,tab);
            }
            a.rule(left,bottom+4,right);
            String message=notice.isEmpty()?Objects.toString(error,""):notice;
            if (message.isBlank() && (icon || tab.equals("tables") || tab.equals("emergency")) && a.items.isEmpty()) message=ui("ManualId");
            a.small(left,bottom+24,message.isBlank()?a.sub:a.brass,a.shorten(a.label,message.isBlank()?ui("EditHint"):message,right-left-272));
            return a.button(right-130,bottom+14,130,36,ui("Apply"),true,true)?1:0;
        } finally { a.click=false; a.blocked=wasBlocked; }
    }

    private void languageRow() {
        String caption=ui("EditLanguage");
        a.text(left,top+6,a.sub,caption);
        float px=left+a.width(caption)+16;
        language=languages.draw(px,top,118,language,codes);
        int translated=map(data,language).size(),percent=100*translated/max(1,totalKeys);
        a.small(px+134,top+8,a.muted,translated>0 && percent==0?"<1%":percent+"%");
        if (focus!=null && focus.format==Format.LANGUAGE) {
            input(newLanguage,"code","",Format.LANGUAGE,right-190,top,118,32,"PTBR");
            a.small(right-58,top+8,a.sub,"Enter");
        } else if (a.button(right-190,top,190,32,ui("AddLanguage"),false,true)) {
            focus=new Input(newLanguage,"code","",Format.LANGUAGE,"");
            buffer=""; caret=0; selectAll=false;
        }
    }
    private void slot(String item,float px,float py,float size) {
        a.box(px,py,size,size,a.iconWell,a.rim);
        if (!item.isEmpty()) a.icon(item,px+size/2,py+size/2,size-6,255);
    }
    private void form(Map<String,Object> m,String page) {
        if (a.hit(x,top,end-x,bottom-top)) scroll=clamp(scroll-a.wheel*52,0,limit);
        y=top-scroll;
        a.blocked=a.my<top || a.my>=bottom;
        a.d.pushClipRect(x,top,end,bottom,true);
        try {
            switch (page) {
                case "text" -> questText();
                case "node" -> node();
                case "rules" -> rules();
                case "chapter","group","label","zone" -> structure();
                case "tasks" -> task(m);
                case "rewards","bonusRewards","entries" -> reward(m,page.equals("entries"));
                case "tables" -> table(m);
                case "emergency" -> emergency(m);
            }
        } finally { a.d.popClipRect(); a.blocked=false; }
        limit=max(0,y+scroll-bottom);
        scroll=min(scroll,limit);
        a.scrollbar(end+7,top,bottom-top,scroll,limit);
    }

    private int fit(ImFont face,String text,int start,int stop,float width) {
        int lo=start,hi=min(stop,start+max(1,(int)width));
        while (lo<hi) {
            int mid=(lo+hi+1)>>>1;
            if (a.width(face,text.substring(start,mid))<=width) lo=mid; else hi=mid-1;
        }
        if (lo>start && lo<stop && Character.isLowSurrogate(text.charAt(lo))) lo--;
        return lo;
    }
    private void input(Map<String,Object> m,String key,String lang,Format format,float px,float py,float width,float height,String hint) {
        boolean hover=a.hit(px,py,width,height), pressed=a.pressed(hover);
        boolean active=focus!=null && focus.matches(m,key,lang);
        String text=active?buffer:lang.isEmpty()?plain(m.get(key)):localized(m,key,lang);
        if (pressed && !active) {
            focus=new Input(m,key,lang,format,text); buffer=text; caret=0; active=true; selectAll=true; firstLine=0;
        } else if (pressed) selectAll=false;
        if (active) {
            focusX=px; focusY=max(py,top); focusHeight=min(py+height,bottom)-focusY; focusWidth=width;
        }
        a.box(px,py,width,height,a.well,active?a.brass:hover?a.ink:a.rim);
        if (text.isEmpty() && !active) { a.small(px+9,py+8,a.muted,a.shorten(a.label,hint,width-18)); return; }
        a.d.pushClipRect(px+6,py+3,px+width-6,py+height-3,true);
        try {
            boolean multi=height>40;
            var starts=new ArrayList<Integer>(); starts.add(0);
            int last=0;
            if (multi) for (int i=0;i<text.length();) {
                if (last<=i) {
                    last=text.indexOf('\n',i);
                    if (last<0) last=text.length();
                }
                int next=fit(a.font,text,i,last,width-20);
                if (next<last) {
                    int space=text.substring(i,next).lastIndexOf(' ');
                    i=space>=0?i+space+1:next==i?text.offsetByCodePoints(i,1):next;
                } else if (last<text.length()) i=last+1;
                else break;
                starts.add(i);
            }
            int cursor=active?caret:0;
            int row=0;
            while (row+1<starts.size() && starts.get(row+1)<=cursor) row++;
            int visible=max(1,(int)((height-8)/21));
            if (active) {
                lineLimit=max(0,starts.size()-visible);
                firstLine=firstLine<0?max(0,row-visible+1):min(firstLine,lineLimit);
            }
            int first=active?firstLine:0;
            if (multi) a.scrollbar(px+width-9,py+6,height-12,first,starts.size()-visible);
            for (int line=first;line<starts.size();line++) {
                float ty=py+6+(line-first)*21;
                if (ty>=py+height) break;
                int start=starts.get(line),stop=line+1<starts.size()?starts.get(line+1):text.length();
                if (stop>start && text.charAt(stop-1)=='\n') stop--;
                String part=text.substring(start,stop);
                float tx=px+9;
                if (!multi && active && !selectAll) tx-=max(0,a.width(a.font,text.substring(0,caret))-width+20);
                if (pressed && !selectAll && a.my>=ty-(line==first?6:0) && (a.my<ty+21 || line==starts.size()-1))
                    caret=fit(a.font,text,start,stop,a.mx-tx+3);
                if (active && selectAll && !part.isEmpty()) a.d.addRectFilled(tx,ty,tx+a.width(a.font,part),ty+20,a.brass);
                a.text(tx,ty,active && selectAll?a.bg:a.ink,part);
                if (active && (!selectAll || text.isEmpty()) && line==row) {
                    float cx=tx+a.width(a.font,text.substring(start,cursor));
                    a.d.addLine(cx,ty,cx,ty+19,a.brass,1);
                }
            }
        } finally { a.d.popClipRect(); }
    }

    private Consumer<String> pick;
    private Map<String,String> choices;
    private List<String> perkSource;
    private String pickerTitle,current,query,filtered;
    private boolean sprites,shapes;
    private final List<String> matches=new ArrayList<>();
    private float offset;

    void openItemPicker() {
        if (target!=null && Set.of("quest","chapter","group").contains(kind) && commit()) itemPicker(target,"icon");
    }
    private void itemPicker(Map<String,Object> m,String k) {
        if (a.items.isEmpty()) { notice=ui("ManualId"); return; }
        open(ui("Picker"),a.items,str(m,k),id->assign(m,k,id));
        sprites=true;
    }
    private void open(String title,Map<String,String> options,String selected,Consumer<String> action) {
        pickerTitle=title; choices=options; current=selected; pick=action;
        sprites=shapes=false; perkSource=null; query=""; filtered=null; confirm=null;
    }
    private void choose(String id) {
        var action=pick; pick=null; action.accept(id);
    }
    private static boolean fuzzy(String s,String needle) {
        int j=0;
        for (int i=0;i<s.length() && j<needle.length();i++) if (s.charAt(i)==needle.charAt(j)) j++;
        return j==needle.length();
    }
    private void filter() {
        if (sprites && choices!=a.items) { choices=a.items; filtered=null; }
        if (perkSource!=null && perkSource!=a.perks) {
            perkSource=a.perks; filtered=null; choices=new LinkedHashMap<>();
            for (String id:perkSource) {
                String key="IGUI_KnoxQuest_Perk_"+id;
                choices.put(id,a.book.fallback().containsKey(key)?a.tr(key):id);
            }
        }
        if (query.equals(filtered)) return;
        filtered=query; offset=0; matches.clear();
        String needle=query.strip().toLowerCase(Locale.ROOT);
        var direct=new ArrayList<String>();
        var partial=new ArrayList<String>();
        for (var entry:choices.entrySet()) {
            String id=entry.getKey();
            if (needle.isEmpty()) { matches.add(id); continue; }
            String key=id.toLowerCase(Locale.ROOT), label=entry.getValue().toLowerCase(Locale.ROOT);
            if (key.equals(needle) || label.equals(needle)) matches.add(id);
            else if (key.contains(needle) || label.contains(needle)) direct.add(id);
            else if (fuzzy(key,needle) || fuzzy(label,needle)) partial.add(id);
        }
        matches.addAll(direct); matches.addAll(partial);
    }
    private void picker(float header) {
        filter();
        a.write(a.display,left,header+15,a.ink,pickerTitle);
        String total=matches.size()+" / "+choices.size();
        a.small(right-a.width(a.label,total),header+20,a.sub,total);
        float bar=header+56;
        a.box(left,bar,right-left-120,36,a.well,a.brass);
        a.d.pushClipRect(left+8,bar,right-128,bar+36,true);
        String text=query.isEmpty()?(sprites?ui("Find"):a.ui("Search")):query+"|";
        a.text(min(left+10,right-132-a.width(a.font,text)),bar+8,query.isEmpty()?a.muted:a.ink,text);
        a.d.popClipRect();
        if (a.button(right-112,bar,112,36,ui("Clear"),false,!query.isEmpty())) { query=""; filter(); }
        top=bar+50;
        int cols=max(1,(int)((right-left+10)/(sprites?292:228)));
        float step=(right-left+10)/cols, row=sprites?(bottom-top)/max(1,(int)((bottom-top)/62)):58;
        float extent=max(0,((matches.size()+cols-1)/cols)*row-(bottom-top));
        offset=clamp(offset-a.wheel*row,0,extent);
        String detail=ui("PickHint");
        if (matches.isEmpty()) a.text(left,top+14,a.sub,ui("NoResults"));
        a.d.pushClipRect(left,top,right,bottom,true);
        try {
            for (int i=(int)(offset/row)*cols;i<matches.size();i++) {
                float py=top+(i/cols)*row-offset, px=left+(i%cols)*step;
                if (py>=bottom) break;
                String id=matches.get(i), name=choices.get(id);
                boolean selected=id.equals(current), hover=a.my>=top && a.my<bottom && a.hit(px,py,step-10,row-6);
                a.box(px,py,step-10,row-6,hover || selected?a.card:a.panel,selected?a.brass:hover?a.ink:a.rim);
                float tx=px+10;
                if (sprites) { slot(id,px+5,py+5,48); tx=px+63; }
                if (shapes) { shape(id,px+26,py+26); tx=px+53; }
                float space=step-30-(tx-px);
                a.write(a.bold,tx,py+(sprites?7:4),selected?a.brass:a.ink,a.shorten(a.bold,name,space));
                a.small(tx,py+(sprites?32:27),a.sub,a.shorten(a.label,id,space));
                if (hover) detail=name+"   /   "+id;
                if (a.pressed(hover)) { choose(id); return; }
            }
        } finally { a.d.popClipRect(); }
        a.scrollbar(right+7,top,bottom-top,offset,extent);
        a.rule(left,bottom+4,right);
        a.small(left,bottom+24,a.sub,a.shorten(a.label,detail,right-left-150));
        if (a.button(right-128,bottom+14,128,36,a.ui("Back"),false,true)) pick=null;
    }

    private void shape(String id,float px,float py) {
        switch (id) {
            case "none" -> slot(str(target,"icon"),px-16,py-16,32);
            case "circle" -> a.d.addCircle(px,py,16,a.ink,32,2);
            case "square","rsquare" -> a.d.addRect(px-15,py-15,px+15,py+15,a.ink,id.equals("square")?0:3,0,2);
            default -> {
                for (var p:NodeShape.path(id)) a.d.pathLineTo(px+p.x()*17,py+p.y()*17);
                a.d.pathStroke(a.ink,ImDrawFlags.Closed,2);
            }
        }
    }

    private void section(String key) {
        String title=ui(key);
        a.write(a.bold,x,y+5,a.ink,title); a.rule(x+a.width(a.bold,title)+16,y+16,end); y+=36;
    }
    private float label(String title) {
        float w=min(246,(end-x)*.39f);
        a.small(x,y+8,a.sub,a.shorten(a.label,title,w-8));
        return x+w;
    }
    private void field(Map<String,Object> m,String key,String title,Format format,String hint) {
        float px=label(title);
        input(m,key,"",format,px,y,end-px,32,hint); y+=40;
    }
    private void field(Map<String,Object> m,String key) {
        field(m,key,key.equals("id")?"ID":ui(key),Format.TEXT,"");
    }
    private void number(Map<String,Object> m,String key,String hint) {
        Format format=switch (key) {
            case "size","iconScale","defaultSize","scale","radius","weight","fluidAmount" -> Format.DECIMAL;
            default -> Format.INTEGER;
        };
        field(m,key,ui(key),format,hint);
    }
    private void color(Map<String,Object> m,String key) {
        float px=label(ui(key));
        int tint=QuestModel.parseHexAbgr(str(m,key),a.well);
        a.box(px,y,32,32,QuestModel.withAlpha(tint,255),a.rim);
        input(m,key,"",Format.TEXT,px+40,y,end-px-40,32,"#RRGGBB"); y+=40;
    }
    private void toggle(Map<String,Object> m,String key) {
        boolean inherit=key.equals("sequentialTasks") && kind.equals("quest");
        boolean on=Boolean.TRUE.equals(m.getOrDefault(key,key.equals("hideUntilUnlocked") && m.containsKey("unlockQuestId")));
        float width=inherit?156:90;
        a.text(x,y+6,a.ink,a.shorten(a.font,ui(key),end-x-width-10));
        String caption=inherit && !m.containsKey(key)?ui("Default"):a.ui(on?"On":"Off");
        if (a.button(end-width,y,width,31,caption,on,true)) {
            if (key.equals("optional") && on && !list(m,"bonusRewards").isEmpty()) notice=ui("BonusHint");
            else if (inherit && m.containsKey(key) && !on) m.remove(key);
            else m.put(key,!on);
        }
        y+=38;
    }
    private void option(Map<String,Object> m,String key,List<String> values,String fallback) {
        float px=label(ui(key));
        String value=str(m,key);
        String text=value.isEmpty()?fallback:values.contains(value)?optionName(key,value):value;
        if (a.button(px,y,end-px-104,32,text,false,true)) {
            var options=new LinkedHashMap<String,String>();
            for (String id:values) options.put(id,optionName(key,id));
            open(ui(key),options,value,id->m.put(key,id));
            shapes=values==SHAPES;
        }
        if (a.button(end-96,y,96,32,ui("Clear"),false,!value.isEmpty())) m.remove(key);
        y+=40;
    }
    private String optionName(String key,String value) {
        return switch (key) {
            case "tier" -> a.ui(value);
            case "schedule" -> value.equals("none")?ui("NoSchedule"):a.ui(value);
            default -> ui(value);
        };
    }
    private void assign(Map<String,Object> m,String key,String id) {
        if (key.equals("items") || key.equals("dependencies")) {
            var values=new ArrayList<Object>((List<?>)m.getOrDefault(key,List.of()));
            if (!values.contains(id)) { values.add(id); m.put(key,values); }
        } else m.put(key,id);
    }
    private void browse(Map<String,Object> m,String key) {
        boolean sprite=key.equals("icon") || key.equals("item") || key.equals("items");
        boolean multiple=key.equals("items") || key.equals("dependencies");
        float px=label(ui(key));
        if (sprite && !multiple) {
            slot(str(m,key),px,y,32);
            if (a.pressed(a.hit(px,y,32,32))) itemPicker(m,key);
            px+=40;
        }
        input(m,key,"",multiple?Format.LIST:Format.TEXT,px,y,end-px-110,32,"");
        boolean available=sprite?!a.items.isEmpty():!key.equals("perk") || !a.perks.isEmpty();
        if (!available && a.hit(end-102,y,102,32)) notice=ui("ManualId");
        if (a.button(end-102,y,102,32,ui(multiple?"Add":"Browse"),false,available)) {
            if (sprite) itemPicker(m,key);
            else if (key.equals("perk")) {
                open(ui(key),Map.of(),str(m,key),id->m.put(key,id));
                perkSource=List.of();
            }
            else {
                var options=new LinkedHashMap<String,String>();
                switch (key) {
                    case "groupId","tableId" -> {
                        for (var row:list(data,key.equals("groupId")?"groups":"tables")) options.put(str(row,"id"),name(row,"titleKey"));
                    }
                    case "nodePreset" -> {
                        for (String id:map(map(data,"pack"),"nodePresets").keySet()) options.put(id,id);
                        for (var chapter:list(data,"chapters")) if (list(chapter,"quests").stream().anyMatch(q->q==target))
                            for (String id:map(chapter,"nodePresets").keySet()) options.put(id,id);
                    }
                    default -> {
                        for (var chapter:list(data,"chapters")) {
                            if (key.equals("autofocusQuestId") && chapter!=target) continue;
                            for (var q:list(chapter,"quests")) if (q!=target) options.put(str(q,"id"),name(q,"titleKey"));
                        }
                    }
                }
                open(ui(key),options,str(m,key),id->assign(m,key,id));
            }
        }
        y+=40;
    }
    private void coords(Map<String,Object> m,boolean world) {
        boolean reveal="MAP_REVEAL".equals(m.get("type"));
        int count=world && !reveal?3:2;
        float step=(end-x-(world?176:0)+8)/count;
        for (int i=0;i<count;i++) {
            String key=List.of("x","y","z").get(i);
            a.small(x+i*step,y+8,a.sub,key.toUpperCase(Locale.ROOT));
            input(m,key,"",reveal || i==2?Format.INTEGER:Format.DECIMAL,x+i*step+22,y,step-30,32,"");
        }
        if (world && a.button(end-168,y,168,32,ui("Here"),false,a.inGame)) { location=m; a.requestHere(); }
        if (world && !a.inGame && a.hit(end-168,y,168,32)) a.worldHint();
        y+=40;
        if (world && !reveal) number(m,"radius","1");
        if (reveal || kind.equals("zone")) {
            for (String key:List.of("w","h")) field(m,key,ui(key),reveal?Format.INTEGER:Format.DECIMAL,"");
        }
    }

    private void translation(Map<String,Object> m,String key) {
        translation(m,key,key,"");
    }
    private void translation(Map<String,Object> m,String key,String title,String hint) {
        float height=key.equals("descKey") || key.equals("hintKey")?96:32;
        a.small(x,y,a.sub,ui(title));
        if (language.equals("EN") && localized(m,key,"EN").codePoints().anyMatch(cp->cp>=0x400 && cp<=0x4ff)) {
            String note=ui("Cyrillic");
            a.small(end-a.width(a.label,note),y,a.brass,note);
        }
        input(m,key,language,Format.TEXT,x,y+21,end-x,height,hint);
        y+=height+26;
        if (!language.equals("EN")) {
            String en=localized(m,key,"EN");
            if (!en.isBlank()) {
                a.small(x,y,a.muted,a.shorten(a.label,"EN: "+en.replace('\n',' '),end-x));
                y+=20;
            }
        }
        y+=6;
    }
    private void questText() {
        translation(target,"titleKey"); translation(target,"subtitleKey"); translation(target,"descKey");
        a.write(a.bold,x,y+3,a.ink,ui("Preview"));
        String syntax=ui("Markup");
        a.small(end-a.width(a.label,syntax),y+5,a.sub,syntax); y+=32;
        String title=name(target,"titleKey"),sub=name(target,"subtitleKey");
        a.rule(x,y,end);
        a.write(a.display,x,y+10,a.ink,a.shorten(a.display,title,end-x));
        if (!sub.isBlank()) a.small(x,y+40,a.sub,a.shorten(a.label,sub,end-x));
        y=markup(name(target,"descKey"),x,y+(sub.isBlank()?44:64),end-x)+14;
        section("Keys");
        field(target,"titleKey"); field(target,"subtitleKey"); field(target,"descKey");
    }
    private float markup(String text,float start,float py,float width) {
        float px=start;
        for (var span:Markup.parse(text)) {
            String s=span.text();
            if (s.equals("\n")) { px=start; py+=22; continue; }
            ImFont face=span.bold()?a.bold:a.font;
            boolean link=span.quest()!=null;
            int color=link || span.color()!=0?a.brass:span.bold()?a.ink:a.sub;
            for (int i=0;i<s.length();) {
                int j=s.indexOf(' ',i);
                if (j==i) { if (px>start) px+=a.width(face," "); i++; continue; }
                if (j<0) j=s.length();
                float len=j-i>width?width+1:a.width(face,s.substring(i,j));
                if (px>start && px+len>start+width) { px=start; py+=22; }
                if (len>width) {
                    j=max(s.offsetByCodePoints(i,1),fit(face,s,i,j,width));
                    len=a.width(face,s.substring(i,j));
                }
                if (py+21>top && py<bottom) {
                    a.write(face,px,py,color,s.substring(i,j));
                    if (link) a.d.addLine(px,py+19,px+len,py+19,a.brass,1);
                }
                px+=len; i=j;
            }
        }
        return py+22;
    }
    private void node() {
        browse(target,"icon"); browse(target,"nodePreset");
        option(target,"shape",SHAPES,ui("Default"));
        option(target,"tier",List.of("standard","milestone","key"),a.ui("standard"));
        number(target,"size",ui("Default")); number(target,"iconScale",ui("Default"));
        section("Position"); coords(target,false);
        field(target,"tags",ui("tags"),Format.LIST,"");
        field(target,"requiresMods",ui("requiresMods"),Format.LIST,"");
    }
    private void rules() {
        browse(target,"dependencies");
        option(target,"dependencyMode",List.of("all","one"),ui("all"));
        number(target,"minRequiredDependencies","0"); number(target,"maxCompletableDependents","");
        toggle(target,"optional"); toggle(target,"sequentialTasks");
        section("Visibility");
        for (String key:List.of("hideUntilDepsComplete","hideDependencyLines","hideDependentLines","hideLockIcon","hideExcludedDependents"))
            toggle(target,key);
        section("Timers"); toggle(target,"autoClaim"); toggle(target,"repeatable");
        number(target,"cooldownSeconds","0");
        option(target,"schedule",List.of("none","daily","weekly"),ui("NoSchedule"));
        a.small(x,y+3,a.sub,a.shorten(a.label,ui("TimingHint"),end-x)); y+=32;
    }
    private void structure() {
        String title=switch (kind) { case "zone" -> "labelKey"; case "label" -> "textKey"; default -> "titleKey"; };
        translation(target,title);
        switch (kind) {
            case "chapter","group" -> {
                browse(target,"icon"); color(target,"titleColor");
                if (kind.equals("chapter")) {
                    browse(target,"groupId"); color(target,"bgTint");
                    option(target,"defaultShape",SHAPES,ui("Default")); number(target,"defaultSize","1");
                    browse(target,"autofocusQuestId"); toggle(target,"sequentialTasks"); toggle(target,"hideUntilUnlocked");
                } else { color(target,"accentHex"); toggle(target,"defaultCollapsed"); }
                field(target,"requiresMods",ui("requiresMods"),Format.LIST,"");
            }
            case "zone" -> {
                coords(target,false); color(target,"tintHex"); browse(target,"unlockQuestId"); toggle(target,"hideUntilUnlocked");
            }
            case "label" -> {
                coords(target,false); color(target,"color"); number(target,"scale","1"); toggle(target,"lockPosition"); browse(target,"clickQuestId");
            }
        }
        section("Keys"); field(target,title);
        if (kind.equals("chapter")) chapterPresets();
    }
    private void chapterPresets() {
        float px=label(ui("nodePreset"));
        input(newPreset,"id","",Format.TEXT,px,y,end-px-116,32,"ID");
        if (a.button(end-108,y,108,32,ui("Add"),false,true)) {
            String id=str(newPreset,"id");
            if (!id.matches("[a-z0-9_]{1,64}") || map(target,"nodePresets").containsKey(id)) notice=ui("Invalid");
            else {
                target.putIfAbsent("nodePresets",new LinkedHashMap<>());
                map(target,"nodePresets").put(id,new LinkedHashMap<>()); newPreset.clear();
            }
        }
        y+=42;
        var presets=map(target,"nodePresets");
        for (String id:presets.keySet()) {
            var preset=map(presets,id);
            a.write(a.bold,x,y+6,a.ink,a.shorten(a.bold,id,end-x-120));
            if (a.button(end-108,y,108,32,ui(confirm==preset?"Confirm":"Delete"),confirm==preset,true)) {
                if (confirm==preset) { presets.remove(id); confirm=null; return; }
                confirm=preset;
            }
            y+=40;
            option(preset,"shape",SHAPES,ui("Default")); number(preset,"size",ui("Default")); number(preset,"iconScale",ui("Default"));
        }
    }

    private void select(int selected) {
        index=selected; scroll=limit=0; confirm=location=null;
    }
    private void back() {
        nested=null; select(outerIndex); listScroll=index*56;
    }
    private void children(Map<String,Object> parent,String key) {
        int size=list(parent,key).size();
        if (a.button(x,y,end-x,34,ui(key)+"   ("+size+")   >",false,true)) {
            outerIndex=index; nested=parent; select(0); listScroll=0;
        }
        y+=44;
    }
    private void collection() {
        var owner=nested!=null?nested:target!=null?target:data;
        String key=nested==null?tab:tab.equals("tables")?"entries":"bonusRewards";
        var rows=list(owner,key);
        int count=rows.size();
        float width=min(302,(right-left)*.34f), first=top+44,last=bottom-44;
        float extent=max(0,count*56-(last-first));
        if (a.hit(left,first,width,last-first)) listScroll-=a.wheel*56;
        listScroll=clamp(listScroll,0,extent);
        if (a.button(left,top,width,34,"+   "+ui("Add"),false,true)) {
            if (key.equals("tables") || key.equals("emergency")) add(owner,key,"");
            else types(key,id->add(owner,key,id));
            return;
        }
        if (count==0) { a.text(left+width+28,top+8,a.sub,ui("Empty")); return; }
        a.d.pushClipRect(left,first,left+width,last,true);
        try {
            for (int i=(int)(listScroll/56);i<count;i++) {
                float py=first+i*56-listScroll;
                if (py>=last) break;
                var row=rows.get(i);
                boolean selected=index==i, hover=a.my>=first && a.my<last && a.hit(left,py,width,52);
                String type=str(row,"type"), title=name(row,key.equals("tables")?"titleKey":"labelKey");
                if (title.isBlank() && row.containsKey("item")) title=a.items.getOrDefault(str(row,"item"),"");
                if (title.isBlank()) title=type.isEmpty()?str(row,"id"):typeName(type,key.equals("tasks"));
                String detail=type.isEmpty()?str(row,"id"):type;
                if (row.containsKey("weight")) detail+="   /   "+ui("weight")+" "+plain(row.get("weight"));
                else if (row.containsKey("item")) detail+="   /   "+row.get("item");
                a.box(left,py,width,52,hover || selected?a.card:a.panel,selected?a.brass:hover?a.ink:a.line);
                String item=row.containsKey("icon")?str(row,"icon"):str(row,"item");
                if (item.isEmpty()) a.small(left+24-a.width(a.label,""+(i+1))/2,py+18,a.sub,""+(i+1));
                else {
                    slot(item,left+5,py+6,40);
                    if (hover && !languages.open && a.hit(left+5,py+6,40,40) && row.get("item") instanceof String id)
                        a.inspector.slot(id,1,"",name(row,"hintKey"),"",true);
                }
                a.write(a.bold,left+54,py+5,selected?a.brass:a.ink,a.shorten(a.bold,title,width-62));
                a.small(left+54,py+28,a.sub,a.shorten(a.label,detail,width-62));
                if (a.pressed(hover)) select(i);
            }
        } finally { a.d.popClipRect(); }
        a.scrollbar(left+width+5,first,last-first,listScroll,extent);
        float btn=(width-12)/3;
        var row=rows.get(index);
        int dir=0;
        if (a.button(left,bottom-34,btn,32,ui("Up"),false,index>0)) dir=-1;
        if (a.button(left+btn+6,bottom-34,btn,32,ui("Down"),false,index<count-1)) dir=1;
        if (dir!=0) { Collections.swap(rows,index,index+dir); select(index+dir); listScroll+=dir*56; }
        if (a.button(left+2*(btn+6),bottom-34,btn,32,ui(confirm==row?"Confirm":"Delete"),confirm==row,true)) {
            if (key.equals("tables") && !references(str(row,"id")).isEmpty()) notice=ui("InUse");
            else if (confirm==row) { rows.remove(index); select(max(0,min(index,rows.size()-1))); return; }
            else confirm=row;
        } else if (a.click) confirm=null;
        x=left+width+26;
        form(row,key);
    }
    private List<Map<String,Object>> references(String id) {
        var result=new ArrayList<Map<String,Object>>();
        for (var ch:list(data,"chapters")) for (var q:list(ch,"quests")) {
            for (var r:list(q,"rewards")) if (id.equals(r.get("tableId"))) result.add(r);
            for (var t:list(q,"tasks")) for (var r:list(t,"bonusRewards")) if (id.equals(r.get("tableId"))) result.add(r);
        }
        return result;
    }
    private void add(Map<String,Object> owner,String key,String type) {
        var row=new LinkedHashMap<String,Object>();
        if (key.equals("entries")) row.put("weight",1);
        else row.put("id",io.github.xhthc.knoxquest.editor.EditSession.fresh(data,key.equals("bonusRewards")?"bonus":key));
        if (key.equals("tables")) { row.put("rolls",1); rows(row,"entries"); }
        else if (key.equals("emergency")) { row.put("count",1); row.put("cooldownSeconds",3600); }
        else changeType(row,type);
        if (key.equals("bonusRewards")) owner.put("optional",true);
        var collection=rows(owner,key); collection.add(row); select(collection.size()-1); listScroll=index*56;
    }
    private String typeName(String type,boolean task) {
        return task || TABLE_TYPES.contains(type) || type.equals("STAGE")?a.ui(type):ui(type);
    }
    private void types(String key,Consumer<String> action) {
        var options=new LinkedHashMap<String,String>();
        if (key.equals("tasks")) {
            for (var t:QuestModel.TaskType.values()) options.put(t.name(),typeName(t.name(),true));
        } else for (var t:QuestModel.RewardType.values()) {
            if (key.equals("entries") && TABLE_TYPES.contains(t.name())) continue;
            options.put(t.name(),typeName(t.name(),false));
        }
        open(ui(key)+"   /   "+ui("type"),options,"",action);
    }
    private void changeType(Map<String,Object> m,String type) {
        if (type.equals(m.get("type"))) return;
        location=null;
        m.keySet().retainAll(Set.of("id","labelKey","hintKey","icon","optional","bonusRewards","teamReward","weight"));
        m.put("type",type);
        if (type.equals("XP")) m.put("amount",1);
        if (type.equals("MAP_REVEAL")) { m.put("w",1); m.put("h",1); }
    }
    private String typeField(Map<String,Object> m,String key) {
        String type=str(m,"type");
        float px=label(ui("type"));
        if (a.button(px,y,end-px,32,typeName(type,key.equals("tasks"))+"   /   "+type,false,true))
            types(key,id->changeType(m,id));
        y+=40;
        if (!key.equals("entries") || m.containsKey("id")) field(m,"id");
        return type;
    }

    private void task(Map<String,Object> m) {
        String type=typeField(m,"tasks");
        translation(m,"labelKey","titleKey",ui("AutoTitle"));
        translation(m,"hintKey","TaskHint","");
        if (!type.equals("CHECKMARK")) {
            // Both loaders resolve legacy targets in count, level, amount order.
            String key=m.containsKey("count")?"count":m.containsKey("level")?"level":m.containsKey("amount")?"amount":
                    type.equals("SKILL")?"level":type.equals("FLUID")?"amount":"count";
            String title=switch (type) { case "SKILL" -> "level"; case "FLUID" -> "Litres"; default -> "count"; };
            field(m,key,ui(title),Format.INTEGER,"1");
        }
        switch (type) {
            case "ITEM","EAT" -> { browse(m,"item"); browse(m,"items"); }
            case "FLUID" -> { field(m,"fluid"); browse(m,"item"); }
            case "SKILL" -> browse(m,"perk");
            case "KILL" -> option(m,"target",List.of("ZOMBIE","CRAWLER"),ui("Any"));
            case "CRAFT" -> { field(m,"target"); browse(m,"item"); }
            case "BUILD" -> {
                option(m,"action",List.of("ENTITY","BARRICADE"),ui("Any"));
                field(m,"target"); field(m,"targets",ui("targets"),Format.LIST,"");
            }
            case "SURVIVE" -> option(m,"unit",List.of("hours","days"),ui("hours"));
            case "ANIMAL" -> {
                option(m,"action",List.of("KILL","BUTCHER","PET","MILK","SHEAR","FEED"),ui("Browse"));
                field(m,"animalType");
            }
            case "LOOT","READ","FISH" -> browse(m,"item");
            case "VISIT" -> coords(m,true);
            case "FARM" -> {
                option(m,"action",List.of("SEED","WATER","PLOW","FERTILIZE","CURE","COMPOST"),ui("Any"));
                field(m,"target");
                if ("COMPOST".equals(m.get("action")) || m.containsKey("item")) browse(m,"item");
            }
            case "HARVEST" -> field(m,"target");
            case "REPAIR" -> option(m,"target",List.of("GENERATOR"),ui("Any"));
            case "DRIVE" -> {
                option(m,"action",List.of("ARRIVE"),ui("Default")); coords(m,true);
                if (!"ARRIVE".equals(m.get("action"))) field(m,"target");
            }
            case "HEAL" -> { option(m,"action",List.of("BANDAGE","DISINFECT","STITCH"),ui("Any")); browse(m,"item"); }
            case "STAGE" -> field(m,"stage");
        }
        switch (type) {
            case "ITEM","FLUID" -> toggle(m,"consume");
            case "CHECKMARK","SKILL","SURVIVE","STAGE","VISIT" -> { }
            default -> { if (!"ARRIVE".equals(m.get("action"))) field(m,"window"); }
        }
        toggle(m,"optional"); children(m,"bonusRewards");
        browse(m,"icon"); section("Keys"); field(m,"labelKey"); field(m,"hintKey");
    }
    private void reward(Map<String,Object> m,boolean entry) {
        String type=typeField(m,entry?"entries":"rewards");
        translation(m,"labelKey","titleKey",ui("AutoTitle"));
        translation(m,"hintKey");
        if (entry) number(m,"weight",""); else toggle(m,"teamReward");
        if (TABLE_TYPES.contains(type)) browse(m,"tableId");
        switch (type) {
            case "ITEM","LOOT_CRATE" -> {
                browse(m,"item"); number(m,"count","1");
                if (type.equals("ITEM")) { field(m,"fluid"); number(m,"fluidAmount",""); }
            }
            case "XP" -> { browse(m,"perk"); field(m,"amount","XP",Format.INTEGER,""); }
            case "TITLE","TRAIT","STAGE","RECIPE" -> field(m,type.toLowerCase(Locale.ROOT));
            case "MAP_REVEAL" -> coords(m,true);
        }
        browse(m,"icon"); section("Keys"); field(m,"labelKey"); field(m,"hintKey");
    }
    private void table(Map<String,Object> m) {
        field(m,"id","ID",Format.TABLE_ID,""); translation(m,"titleKey"); number(m,"rolls","1");
        children(m,"entries");
        double sum=0;
        var entries=list(m,"entries");
        for (var entry:entries) if (entry.get("weight") instanceof Number n) sum+=n.doubleValue();
        for (int i=0;i<entries.size();i++) {
            var entry=entries.get(i);
            if (y+44>top && y<bottom) {
                String item=str(entry,entry.containsKey("icon")?"icon":"item");
                String label=name(entry,"labelKey");
                if (label.isBlank()) label=item.isBlank()?typeName(str(entry,"type"),false):a.items.getOrDefault(item,item);
                String weight=plain(entry.get("weight"));
                if (entry.get("weight") instanceof Number n && sum>0)
                    weight+="   /   "+round(n.doubleValue()*1000/sum)/10.0+"%";
                float wx=end-a.width(a.font,weight)-6;
                if (!item.isEmpty()) slot(item,x,y,38);
                a.text(x+48,y+9,a.ink,a.shorten(a.font,label,wx-x-58)); a.text(wx,y+9,a.sub,weight);
                if (a.pressed(a.hit(x,y,end-x,42))) { outerIndex=index; nested=m; select(i); listScroll=i*56; }
            }
            y+=44;
        }
        section("Keys"); field(m,"titleKey");
    }
    private void emergency(Map<String,Object> m) {
        field(m,"id"); translation(m,"labelKey"); browse(m,"item"); number(m,"count","1"); number(m,"cooldownSeconds","");
        section("Keys"); field(m,"labelKey");
    }
}
