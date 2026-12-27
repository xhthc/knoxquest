package io.github.xhthc.knoxquest.core;

import io.github.xhthc.knoxquest.core.QuestModel.*;
import java.util.*;
import java.util.function.Function;

public final class ItemInspection {
    public record Rect(float x,float y,float width,float height) {}
    public static Rect icon(float x,float y,float slot,float size,float aspect) {
        float w=size*Math.min(1,aspect),h=size*Math.min(1,1/aspect);
        return new Rect(x+(slot-w)*.5f,y+(slot-h)*.5f,w,h);
    }
    public static String stack(int count) { return count>1?Integer.toString(count):""; }
    public static boolean details(boolean shift,boolean editing,boolean diagnostics) { return shift || editing || diagnostics; }
    public static float weight(double value,double max) { return (float)Math.sqrt(value/max); }
    public static float anchor(float cursor,float size,float screen) {
        float pos=cursor+14;
        if (pos+size>screen-8) pos=cursor-14-size;
        return Math.max(8,Math.min(pos,screen-size-8));
    }
    public static final class Page {
        public final String item,hint;
        public int tab,recipe,expanded=-1;
        public String query="";
        public float scroll,limit;
        public boolean searching,detail;
        public void filter(String text) { query=text; scroll=limit=recipe=0; expanded=-1; }
        Page(String item,String hint,int tab) { this.item=item; this.hint=hint; this.tab=tab; }
    }
    private final Deque<Page> history=new ArrayDeque<>();
    public Page page() { return history.peek(); }
    public void open(String id,String hint,int tab) {
        if (history.size()>=64) history.removeLast();
        history.push(new Page(id,hint,tab));
    }
    public boolean canBack() { return history.size()>1; }
    public void back() { if (canBack()) history.pop(); }
    public boolean escape() {
        if (history.isEmpty()) return false;
        history.clear(); return true;
    }
    public static boolean activate(boolean choice,boolean left,boolean right,boolean shortcut,boolean typing) {
        return (choice?right:left) || (shortcut && !typing);
    }

    public static List<String> accepted(TaskSpec task) {
        var items=new LinkedHashSet<String>();
        if (task.params().get("item") instanceof String item) items.add(item);
        if (task.params().get("items") instanceof List<?> more) for (Object id:more) items.add((String)id);
        return List.copyOf(items);
    }

    public static String title(TaskSpec task,Book book,Function<String,String> tr,Function<String,String> name,String resource) {
        String key="IGUI_KnoxQuest_"+task.type(),label=tr.apply(task.labelKey()).strip();
        if (!label.isBlank() && book.strings().values().stream().noneMatch(dict->label.equalsIgnoreCase(dict.get(key)))) return label;
        if (task.type()==TaskType.ITEM) {
            var ids=accepted(task);
            return name.apply(ids.getFirst())+(ids.size()>1?" (+"+(ids.size()-1)+")":"");
        }
        if (resource.isBlank()) return tr.apply(key);
        return switch(task.type()) {
            case FLUID -> resource+"  "+task.target()+" "+tr.apply("IGUI_KnoxQuest_Litre");
            case SKILL -> resource+"  "+task.target();
            default -> resource;
        };
    }
}
