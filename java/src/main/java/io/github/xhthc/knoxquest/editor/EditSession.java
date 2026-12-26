package io.github.xhthc.knoxquest.editor;

import java.util.*;
import java.util.regex.Pattern;

/** The current document and history never alias caller-owned drafts. */
public final class EditSession {
    private final EditorHistory<Map<String,Object>> history=new EditorHistory<>();
    private Map<String,Object> current, saved, clipboard;
    public EditSession(Map<String,Object> original) { current=saved=copy(original); }
    public Map<String,Object> draft() { return copy(current); }
    public String json() { return MiniJsonWriter.write(current); }
    public boolean dirty() { return current!=saved; }
    public void saved() { saved=current; }
    public void apply(Map<String,Object> data) {
        if (data.equals(current)) return;
        history.push(current); current=copy(data);
    }
    public boolean undo() { return move(true); }
    public boolean redo() { return move(false); }
    private boolean move(boolean back) {
        var previous=current; current=history.move(current,back); return previous!=current;
    }

    @SuppressWarnings("unchecked")
    public static <T> T copy(T value) {
        if (value instanceof Map<?,?> m) {
            var result=new LinkedHashMap<String,Object>();
            m.forEach((k,v)->result.put((String)k,copy(v))); return (T)result;
        }
        if (value instanceof List<?> list) {
            var result=new ArrayList<>(list.size());
            for (var item:list) result.add(copy(item)); return (T)result;
        }
        return value;
    }
    @SuppressWarnings("unchecked")
    public static List<Map<String,Object>> rows(Map<String,Object> data,String field) {
        return (List<Map<String,Object>>)data.computeIfAbsent(field,k->new ArrayList<>());
    }
    public static Map<String,Object> find(Map<String,Object> data,String field,String id) {
        for (var m:rows(data,field)) if (id.equals(m.get("id"))) return m;
        throw new IllegalArgumentException("Unknown "+field+": "+id);
    }
    @SuppressWarnings("unchecked")
    public static Map<String,String> lang(Map<String,Object> data,String key) {
        return (Map<String,String>)data.get(key);
    }
    public static String fresh(Map<String,Object> data,String prefix) {
        var used=new HashSet<String>();
        for (String part:List.of("groups","chapters","tables")) for (var row:rows(data,part)) {
            used.add((String)row.get("id"));
            if (part.equals("chapters")) for (String field:List.of("quests","zones","canvasLabels"))
                if (row.containsKey(field)) for (var child:rows(row,field)) used.add((String)child.get("id"));
        }
        String base=prefix.substring(0,Math.min(54,prefix.length()));
        for (int i=1;;i++) if (!used.contains(base+"_"+i)) return base+"_"+i;
    }
    public void copyQuest(Map<String,Object> chapter,String id) { clipboard=copy(find(chapter,"quests",id)); }
    public boolean copied() { return clipboard!=null; }
    public String paste(Map<String,Object> data,Map<String,Object> chapter,float x,float y,boolean detached,boolean link) {
        if (!copied()) throw new IllegalArgumentException("Empty clipboard");
        String original=(String)clipboard.get("id");
        if (link) {
            rows(chapter,"quest_links").add(new LinkedHashMap<>(Map.of("questId",original,"x",x,"y",y)));
            return original;
        }
        var q=copy(clipboard);
        String id=fresh(data,original);
        q.put("id",id); q.put("chapterId",chapter.get("id")); q.put("x",x); q.put("y",y);
        if (detached) { q.remove("dependencies"); q.remove("minRequiredDependencies"); }
        for (String field:List.of("titleKey","subtitleKey","descKey")) if (q.get(field) instanceof String key) {
            for (String locale:List.of("EN","RU")) {
                var lang=lang(data,locale);
                if (lang.containsKey(key)) { lang.put(id+"_"+field,lang.get(key)); q.put(field,id+"_"+field); }
            }
        }
        rows(chapter,"quests").add(q); return id;
    }
    public static void deleteQuest(Map<String,Object> data,String id) {
        for (var ch:rows(data,"chapters")) {
            rows(ch,"quests").removeIf(q->id.equals(q.get("id")));
            ch.remove("autofocusQuestId",id);
            if (ch.containsKey("quest_links")) rows(ch,"quest_links").removeIf(m->id.equals(m.get("questId")));
            if (ch.containsKey("canvasLabels")) for (var m:rows(ch,"canvasLabels")) m.remove("clickQuestId",id);
            if (ch.containsKey("zones")) for (var m:rows(ch,"zones")) if (m.remove("unlockQuestId",id)) m.remove("hideUntilUnlocked");
            for (var q:rows(ch,"quests")) if (q.get("dependencies") instanceof List<?> deps && deps.remove(id)) trimThreshold(q,deps);
        }
        String pattern="\\[\\[quest:"+Pattern.quote(id)+"\\|([^]]*)]]";
        for (String locale:List.of("EN","RU")) lang(data,locale).replaceAll((k,v)->v.replaceAll(pattern,"$1"));
    }
    public static void trimThreshold(Map<String,Object> q,List<?> deps) {
        if (q.get("minRequiredDependencies") instanceof Number n && n.intValue()>deps.size()) q.put("minRequiredDependencies",deps.size());
    }
    public static void generate(Map<String,Object> data,Map<String,Object> chapter,Map<String,String> items,float x,float y) {
        int i=0;
        for (var item:new TreeMap<>(items).entrySet()) {
            String id=fresh(data,"item"), key=id+"_title";
            for (String locale:List.of("EN","RU")) lang(data,locale).put(key,item.getValue());
            var task=Map.of("id","find","type","ITEM","item",item.getKey(),"consume",false);
            rows(chapter,"quests").add(copy(Map.of("id",id,"titleKey",key,"descKey","IGUI_KnoxQuest_GeneratedItem",
                    "icon",item.getKey(),"x",x+2*(i%5),"y",y+2*(i/5),"tasks",List.of(task))));
            i++;
        }
    }
}
