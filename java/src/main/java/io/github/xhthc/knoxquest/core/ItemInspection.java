package io.github.xhthc.knoxquest.core;

import io.github.xhthc.knoxquest.core.QuestModel.*;
import java.util.*;
import java.util.function.Function;

public final class ItemInspection {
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
        if (!label.isBlank() && !label.equalsIgnoreCase(book.tr(key,false))
                && !label.equalsIgnoreCase(book.tr(key,true))) return label;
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
