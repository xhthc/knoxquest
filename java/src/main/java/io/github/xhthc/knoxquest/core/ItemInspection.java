package io.github.xhthc.knoxquest.core;

import io.github.xhthc.knoxquest.core.QuestModel.*;
import io.github.xhthc.knoxquest.runtime.RecipeIndex.LootSpotInfo;
import java.util.*;
import java.util.function.*;

public final class ItemInspection {
    public record Rect(float x,float y,float width,float height) {}
    public static Rect icon(float x,float y,float slot,float size,float aspect) {
        float w=size*Math.min(1,aspect),h=size*Math.min(1,1/aspect);
        return new Rect(x+(slot-w)*.5f,y+(slot-h)*.5f,w,h);
    }
    public static String stack(int count) { return count>1?Integer.toString(count):""; }
    public static boolean details(boolean shift,boolean editing,boolean diagnostics) { return shift || editing || diagnostics; }
    public static float weight(double value,double max) { return (float)Math.sqrt(value/max); }
    private static final List<String> BINS=List.of("TruckBed","GloveBox","SeatFront","SeatRear","Seat","TrunkHeavy","TrunkSports","TrunkStandard","Trunk");
    public static String location(LootSpotInfo spot,Function<String,String> tr) {
        String[] parts=spot.key().split("\\|");
        String source=parts.length==0?"":parts[0];
        if (source.equals("Floor:Generator")) return tr.apply("FloorGeneratorHint");
        String exact=tr.apply(source);
        if (!exact.isBlank()) return exact;
        if (source.startsWith("Vehicle:")) {
            String id=source.substring(8);
            for (String bin:BINS) if (id.endsWith(bin)) {
                String vehicle=tr.apply("Vehicle_"+id.substring(0,id.length()-bin.length()));
                return (vehicle.isEmpty()?tr.apply("Vehicle"):vehicle)+" · "+tr.apply(bin);
            }
            return tr.apply("Vehicle");
        }
        String bin="";
        for (String part:parts) {
            int colon=part.indexOf(':');
            if (colon<1) continue;
            String room=tr.apply("Room_"+part.substring(0,colon));
            String container=tr.apply("Bin_"+part.substring(colon+1));
            if (!room.isEmpty()) return container.isEmpty() || room.equalsIgnoreCase(container)?room:room+" · "+container;
            if (bin.isEmpty()) bin=container;
        }
        String words=LootSpotInfo.humanize(source);
        String category=new LootSpotInfo(source,spot.weight()).location(tr);
        if (category.equals(words)) category=tr.apply(words.split(" ",2)[0]);
        if (category.isBlank()) return bin.isEmpty()?tr.apply("Unknown"):bin;
        return bin.isEmpty() || category.equalsIgnoreCase(bin)?category:category+" · "+bin;
    }
    public static <T> String previewPlaces(boolean craftable,List<T> spots,Function<T,String> location,String unknown) {
        var places=new LinkedHashSet<String>();
        for (var spot:spots) {
            String place=location.apply(spot);
            if (place.equals(unknown)) continue;
            places.add(place);
            if (places.size()==(craftable?2:4)) break;
        }
        return places.isEmpty() && !spots.isEmpty()?unknown:String.join(", ",places);
    }
    public static List<LootSpotInfo> visibleSpots(List<LootSpotInfo> spots,Function<LootSpotInfo,String> location,String unknown,boolean details) {
        if (details || spots.size()<2) return spots;
        var named=spots.stream().filter(s->!unknown.equals(location.apply(s))).toList();
        return named.isEmpty()?spots:named;
    }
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

    public static String alternatives(List<String> ids,Function<String,String> name) {
        return ids.size()<2?"":String.join(", ",ids.stream().map(name).distinct().skip(1).toList());
    }

    public static String fitTitle(String title,float max,ToDoubleFunction<String> width,BiFunction<String,Float,String> shorten) {
        int split=title.lastIndexOf(" (+");
        if (split<0) return shorten.apply(title,max);
        int end=title.indexOf(')',split+3);
        if (end<0) return shorten.apply(title,max);
        String suffix=title.substring(split);
        // Keep trailing conditions when they fit. The full title remains available on hover.
        if (end+1<title.length() && width.applyAsDouble(suffix)>=max) suffix=title.substring(split,end+1);
        return shorten.apply(title.substring(0,split),max-(float)width.applyAsDouble(suffix))+suffix;
    }

    public static boolean anyOne(List<TaskSpec> tasks) {
        for (var task:tasks) if (!task.optional()) return false;
        return !tasks.isEmpty();
    }

    public static String title(TaskSpec task,Book book,Function<String,String> tr,Function<String,String> name,String resource) {
        String key="IGUI_KnoxQuest_"+task.type(),label=tr.apply(task.labelKey()).strip();
        if (!label.isBlank() && book.strings().values().stream().noneMatch(dict->label.equalsIgnoreCase(dict.get(key)))) return label;
        var params=task.params();
        String caption=resource.isBlank()?tr.apply(key):switch(task.type()) {
            case FLUID -> resource+"  "+task.target()+" "+tr.apply("IGUI_KnoxQuest_Litre");
            case SKILL -> resource+"  "+task.target();
            default -> resource;
        };
        if (params.get("action") instanceof String action) {
            String text=tr.apply(task.type()==TaskType.ANIMAL && action.equals("KILL")?"IGUI_KnoxQuest_Slaughter":"IGUI_KnoxQuest_Inspector_"+action);
            if (!text.isBlank() && !text.equals(resource)) caption=resource.isBlank()?text:text+" · "+caption;
        }
        if (params.containsKey("item") || params.containsKey("items")) {
            var ids=accepted(task);
            if (!ids.isEmpty()) caption=(task.type()==TaskType.ITEM?"":caption+" · ")+name.apply(ids.getFirst())+(ids.size()>1?" (+"+(ids.size()-1)+")":"");
        }
        if (params.get("animalType") instanceof String type) caption+=" · "+type;
        if (params.get("target") instanceof String target && resource.isBlank() && !target.equals(params.get("action"))
                && !target.equals(params.get("animalType")) && !target.equals(params.get("item"))) {
            String text=tr.apply("IGUI_KnoxQuest_Inspector_"+target);
            caption+=" · "+(text.isBlank()?target:text);
        }
        if (task.type()==TaskType.STAGE && params.get("stage") instanceof String stage) caption+=" · "+stage;
        if (params.get("window") instanceof String window) caption+=" · "+window.replace("-",":00–")+":00";
        if (task.type()==TaskType.SURVIVE) caption+=" · "+tr.apply("IGUI_KnoxQuest_Inspector_"+params.getOrDefault("unit","hours"));
        return caption;
    }
}
