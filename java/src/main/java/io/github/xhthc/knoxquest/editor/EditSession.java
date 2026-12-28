package io.github.xhthc.knoxquest.editor;

import io.github.xhthc.knoxquest.core.ClientPrefs;
import io.github.xhthc.knoxquest.core.QuestModel.Book;
import java.util.*;
import java.util.regex.Pattern;

/** The current document and history never alias caller-owned drafts. */
public final class EditSession {
    private final EditorHistory<Map<String,Object>> history=new EditorHistory<>();
    private Map<String,Object> current, saved, clipboard;
    private boolean copiedSequence;
    public EditSession(Map<String,Object> original) { current=saved=copy(original); }
    public static Map<String,Object> create(String id,String title,String author,String code,boolean replace,String first,String confirm) {
        PackWriter.id(id);
        var pack=new LinkedHashMap<String,Object>(Map.of("id",id,"nameKey","name","author",author,"version","1","priority",0,"defaultLanguage",code));
        if (replace) pack.put("replacesPacks",List.of("vanilla_b42"));
        String prefix=id.substring(0,Math.min(54,id.length()))+(id.length()>54?"_"+Integer.toHexString(id.hashCode()):"");
        String icon="Base.Journal";
        var group=Map.of("id",prefix,"titleKey","name","icon",icon,"order",1);
        var quest=Map.of("id",prefix,"titleKey","first","descKey","confirm","icon",icon,"tasks",List.of(Map.of("id","step","type","CHECKMARK")));
        var chapter=Map.of("id",prefix,"groupId",prefix,"titleKey","name","icon",icon,"order",1,"quests",List.of(quest));
        var data=new LinkedHashMap<String,Object>(Map.of("pack",pack,"groups",List.of(group),"chapters",List.of(chapter),"tables",List.of(),"emergency",List.of()));
        data.put("EN",Map.of("name",title,"first","First steps","confirm","Read the instructions, then tick the box."));
        data.put(code,Map.of("name",title,"first",first,"confirm",confirm));
        return data;
    }

    /** A copy coexists with the source, so all registry-wide identifiers need new names. */
    public static Map<String,Object> asCopy(Map<String,Object> source,String id) {
        var data=copy(source);
        @SuppressWarnings("unchecked") var pack=(Map<String,Object>)data.get("pack");
        pack.put("id",PackWriter.id(id));
        var groups=rename(data,rows(data,"groups"));
        var chapters=rename(data,rows(data,"chapters"));
        var tables=rename(data,rows(data,"tables"));
        var quests=rename(data,rows(data,"chapters").stream().flatMap(c->rows(c,"quests").stream()).toList());
        for (var ch:rows(data,"chapters")) {
            ch.put("groupId",groups.get(ch.get("groupId")));
            remap(ch,chapters,quests,tables);
        }
        for (String code:languages(data)) lang(data,code).replaceAll((k,v)->links(v,quests));
        return data;
    }
    static Map<String,String> rename(Map<String,Object> data,List<Map<String,Object>> rows) {
        var names=new HashMap<String,String>();
        for (var row:rows) {
            String old=PackWriter.id(row.get("id")), id=fresh(data,old);
            if (names.put(old,id)!=null) throw new IllegalArgumentException("Duplicate ID: "+old);
            row.put("id",id);
        }
        return names;
    }
    private static final Pattern LINK=Pattern.compile("\\[\\[quest:([a-z0-9_]+)\\|");
    static String links(String text,Map<String,String> ids) {
        return LINK.matcher(text).replaceAll(m->"[[quest:"+ids.getOrDefault(m.group(1),m.group(1))+"|");
    }
    @SuppressWarnings("unchecked")
    static void remap(Object obj,Map<String,String> chapters,Map<String,String> quests,Map<String,String> tables) {
        if (obj instanceof List<?> list) for (Object child:list) remap(child,chapters,quests,tables);
        if (!(obj instanceof Map)) return;
        var row=(Map<String,Object>)obj;
        for (var entry:row.entrySet()) {
            Object value=entry.getValue();
            switch (entry.getKey()) {
                case "chapterId" -> entry.setValue(chapters.getOrDefault(value,(String)value));
                case "tableId" -> entry.setValue(tables.getOrDefault(value,(String)value));
                case "questId","clickQuestId","unlockQuestId","autofocusQuestId" -> entry.setValue(quests.getOrDefault(value,(String)value));
                case "dependencies" -> ((List<String>)value).replaceAll(k->quests.getOrDefault(k,k));
                default -> remap(value,chapters,quests,tables);
            }
        }
    }
    public Map<String,Object> draft() { return copy(current); }
    public String json() { return MiniJsonWriter.write(current); }
    public String wireJson() { return MiniJsonWriter.compact(current); }
    public boolean dirty() { return current!=saved; }
    public void unsaved() { saved=null; }
    /** A reply belongs to the submitted history state even after undo or subsequent edits. */
    public Runnable beginSave() {
        var submitted=current;
        return () -> saved=submitted;
    }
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
        if (data.containsKey(field)) return (List<Map<String,Object>>)data.get(field);
        return (List<Map<String,Object>>)data.computeIfAbsent(field,k->new ArrayList<>());
    }
    public static Map<String,Object> find(Map<String,Object> data,String field,String id) {
        for (var m:rows(data,field)) if (id.equals(m.get("id"))) return m;
        throw new IllegalArgumentException("Unknown "+field+": "+id);
    }
    private static final Set<String> PARTS=Set.of("pack","groups","chapters","tables","emergency");
    public static List<String> languages(Map<String,Object> data) {
        var codes=new ArrayList<String>();
        for (var key:data.keySet()) if (!PARTS.contains(key)) {
            if (!ClientPrefs.validLanguage(key) || !(data.get(key) instanceof Map)) throw new IllegalArgumentException("Invalid language: "+key);
            codes.add(key);
        }
        if (codes.isEmpty()) throw new IllegalArgumentException("Missing pack language");
        Collections.sort(codes);
        return codes;
    }
    public static void addLanguage(Map<String,Object> data,String code) {
        if (!ClientPrefs.validLanguage(code) || data.containsKey(code)) throw new IllegalArgumentException("Invalid language: "+code);
        data.put(code,new LinkedHashMap<String,String>());
    }
    public static String sourceLanguage(Map<String,Object> data) {
        String primary=(String)((Map<?,?>)data.get("pack")).get("defaultLanguage");
        if (primary!=null && data.containsKey(primary)) return primary;
        return data.containsKey("EN")?"EN":languages(data).getFirst();
    }
    @SuppressWarnings("unchecked")
    public static Map<String,String> lang(Map<String,Object> data,String key) {
        return (Map<String,String>)data.get(key);
    }
    public static String fresh(Map<String,Object> data,String prefix) {
        String pack=PackWriter.id(((Map<?,?>)data.get("pack")).get("id"));
        return pack.substring(0,Math.min(17,pack.length()))+"_"+prefix.substring(0,Math.min(13,prefix.length()))
                +"_"+UUID.randomUUID().toString().replace("-","");
    }
    public void copyQuest(Map<String,Object> chapter,String id) {
        clipboard=copy(find(chapter,"quests",id));
        copiedSequence=(boolean)chapter.getOrDefault("sequentialTasks",false);
    }
    public boolean copied() { return clipboard!=null; }
    public String paste(Map<String,Object> data,Map<String,Object> chapter,float x,float y,boolean detached,boolean link) {
        return paste(data,chapter,x,y,detached,link,null);
    }
    public String paste(Map<String,Object> data,Map<String,Object> chapter,float x,float y,boolean detached,boolean link,Book preview) {
        if (!copied()) throw new IllegalArgumentException("Empty clipboard");
        String original=(String)clipboard.get("id");
        var q=link?new LinkedHashMap<String,Object>():copy(clipboard);
        q.put("x",x); q.put("y",y);
        if (link) q.put("questId",original);
        PackTransfer.placeQuest(data,chapter,q,Set.of(original),preview);
        if (link) {
            rows(chapter,"quest_links").add(q);
            return original;
        }
        if (copiedSequence!=(boolean)chapter.getOrDefault("sequentialTasks",false)) q.putIfAbsent("sequentialTasks",copiedSequence);
        String id=fresh(data,"quest");
        q.put("id",id); q.put("chapterId",chapter.get("id"));
        if (detached) { q.remove("dependencies"); q.remove("minRequiredDependencies"); }
        for (String field:List.of("titleKey","subtitleKey","descKey")) if (q.get(field) instanceof String key) {
            for (String locale:languages(data)) {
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
        for (String locale:languages(data)) lang(data,locale).replaceAll((k,v)->v.replaceAll(pattern,"$1"));
    }
    public static void trimThreshold(Map<String,Object> q,List<?> deps) {
        if (q.get("minRequiredDependencies") instanceof Number n && n.intValue()>deps.size()) q.put("minRequiredDependencies",deps.size());
    }
    public static void generate(Map<String,Object> data,Map<String,Object> chapter,Map<String,String> items,float x,float y) {
        int i=0;
        var titles=lang(data,sourceLanguage(data));
        for (var item:new TreeMap<>(items).entrySet()) {
            String id=fresh(data,"item"), key=id+"_title";
            titles.put(key,item.getValue());
            var task=Map.of("id","find","type","ITEM","item",item.getKey(),"consume",false);
            rows(chapter,"quests").add(copy(Map.of("id",id,"titleKey",key,"descKey","IGUI_KnoxQuest_GeneratedItem",
                    "icon",item.getKey(),"x",x+2*(i%5),"y",y+2*(i/5),"tasks",List.of(task))));
            i++;
        }
    }
}
