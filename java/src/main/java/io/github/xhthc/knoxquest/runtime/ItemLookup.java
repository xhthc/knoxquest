package io.github.xhthc.knoxquest.runtime;

import io.github.xhthc.knoxquest.runtime.RecipeIndex.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import zombie.characters.skills.PerkFactory;
import zombie.core.Translator;
import zombie.entity.components.fluids.Fluid;
import zombie.entity.components.resources.ResourceType;
import zombie.scripting.ScriptManager;
import zombie.scripting.entity.components.crafting.CraftRecipe;
import zombie.scripting.entity.components.crafting.InputScript;
import zombie.scripting.entity.components.crafting.OutputScript;
import zombie.scripting.objects.*;

/** One session. Only poll() and its callees touch the game's recipe and skill registries. */
public final class ItemLookup {
    private static final long BUILD_BUDGET_NS = 4_000_000L;
    public static volatile ItemLookup current=new ItemLookup();
    private final Map<String,String> names=new ConcurrentHashMap<>();
    private final Map<String,List<LootSpotInfo>> loot=new ConcurrentHashMap<>();
    private final Queue<String> requests=new ArrayBlockingQueue<>(64),labels=new ArrayBlockingQueue<>(128);
    private final Set<String> pending=ConcurrentHashMap.newKeySet();
    private volatile RecipeIndex recipes;
    private volatile boolean requested;
    private long nextLoot,nextBuild;
    private RecipeIndex building;
    private List<CraftRecipe> craftQueue;
    private List<Recipe> legacyQueue;
    private Map<ItemTag,List<Item>> tagCache;
    private int craftPos,legacyPos;
    private boolean loggedBuildError;

    public ItemLookup() {}
    private ItemLookup(RecipeIndex existing) { this.recipes=existing; }
    /** Keep the indexed recipe graph across UI-only reloads when game language did not change. */
    public static ItemLookup preservingRecipes(ItemLookup previous) {
        return previous!=null && previous.recipes!=null ? new ItemLookup(previous.recipes) : new ItemLookup();
    }

    public RecipeIndex index() { return recipes; }
    public void requestRecipes() { requested=true; }
    public List<LootSpotInfo> spots(String id) {
        var result=loot.get(id);
        if (result==null && pending.add(id) && (loot.containsKey(id) || !requests.offer(id))) pending.remove(id);
        return result==null?List.of():result;
    }
    public boolean loaded(String id) { return loot.containsKey(id); }
    public String name(String kind,String id) {
        if (id.isBlank()) return "";
        String key=kind+":"+id;
        String value=names.get(key);
        if (value==null && names.putIfAbsent(key,id)==null && !labels.offer(key)) names.remove(key);
        return value==null?id:value;
    }

    public String poll() {
        for (int i=0;i<16;i++) {
            String key=labels.poll();
            if (key==null) break;
            try {
                int split=key.indexOf(':'); String id=key.substring(split+1);
                String name=switch(key.substring(0,split)) {
                    case "ITEM" -> ScriptManager.instance.FindItem(id).getDisplayName();
                    case "SKILL" -> PerkFactory.Perks.FromString(id).getName();
                    case "FLUID" -> Fluid.Get(id).getTranslatedName();
                    default -> {
                        var recipe=ScriptManager.instance.getCraftRecipe(id);
                        if (recipe!=null) yield recipe.getTranslationName();
                        var legacy=ScriptManager.instance.getRecipe(id);
                        yield legacy==null?Translator.getRecipeName(id):legacy.getName();
                    }
                };
                if (name!=null && !name.isBlank()) names.put(key,name);
            } catch (Throwable unavailable) { /* Keep the pack ID. */ }
        }
        if ((!requested || recipes!=null) && requests.isEmpty()) return null;
        long now=System.nanoTime();
        if (requested && recipes==null) {
            if (building!=null) {
                stepBuild(BUILD_BUDGET_NS);
            } else if (nextBuild==0 || now-nextBuild>=0) {
                try {
                    var scripts=ScriptManager.instance;
                    if (scripts!=null && !scripts.getAllItems().isEmpty()) {
                        startBuild(List.copyOf(scripts.getAllCraftRecipes()),List.copyOf(scripts.getAllRecipes()));
                        stepBuild(BUILD_BUDGET_NS);
                    } else {
                        nextBuild=now+1_000_000_000L;
                    }
                } catch (Throwable loading) {
                    failBuild(now,loading);
                }
            }
        }
        if (nextLoot!=0 && now-nextLoot<0) return null;
        String id=requests.poll();
        if (id!=null) nextLoot=now+100_000_000L;
        return id;
    }

    private void failBuild(long now,Throwable loading) {
        building=null; craftQueue=null; legacyQueue=null; tagCache=null; craftPos=0; legacyPos=0;
        nextBuild=now+1_000_000_000L;
        if (!loggedBuildError) {
            loggedBuildError=true;
            System.err.println("[KnoxQuest] Recipe index build failed: "+loading);
        }
    }

    void startBuild(List<CraftRecipe> craftRecipes,List<Recipe> legacyRecipes) {
        building=new RecipeIndex();
        craftQueue=craftRecipes;
        legacyQueue=legacyRecipes;
        tagCache=new HashMap<>();
        craftPos=0;
        legacyPos=0;
    }

    boolean stepBuild(long budgetNs) {
        if (building==null) return recipes!=null;
        long deadline=System.nanoTime()+Math.max(0L,budgetNs);
        int processed=0;
        try {
            while (craftPos<craftQueue.size()) {
                var r=craftQueue.get(craftPos++);
                building.add(()->craft(r,tagCache));
                if (++processed>=1 && System.nanoTime()>=deadline) return false;
            }
            while (legacyPos<legacyQueue.size()) {
                var r=legacyQueue.get(legacyPos++);
                building.add(()->legacy(r));
                if (++processed>=1 && System.nanoTime()>=deadline) return false;
            }
            recipes=building;
            building=null; craftQueue=null; legacyQueue=null; tagCache=null;
            return true;
        } catch (Throwable loading) {
            failBuild(System.nanoTime(),loading);
            return false;
        }
    }

    public void receive(String id,String data) {
        if (id==null || !pending.contains(id)) return;
        var spots=new ArrayList<LootSpotInfo>();
        if (data!=null && data.length()<=4096) for (String line:data.split("\n",11)) {
            int i=line.indexOf('\t');
            if (i<=0 || i>256) continue;
            try {
                double weight=Double.parseDouble(line.substring(i+1));
                String key=line.substring(0,i);
                if (Double.isFinite(weight) && (weight>0 || weight==0 && key.equals("Floor:Generator"))) spots.add(new LootSpotInfo(key,weight));
            } catch (NumberFormatException ignored) { }
            if (spots.size()==10) break;
        }
        loot.put(id,List.copyOf(spots));
        pending.remove(id);
    }

    private static String display(String value,String fallback) { return value==null || value.isBlank()?fallback:value; }
    private static String fluids(List<Fluid> fluids,String fallback) {
        if (fluids==null || fluids.isEmpty()) return fallback;
        return RecipeIndex.alternatives(fluids,f->display(f.getTranslatedName(),f.getFluidTypeString()));
    }
    private static FluidInfo consumed(InputScript in) {
        if (in==null || in.getResourceType()!=ResourceType.Fluid) return null;
        String filter=display(in.getInputFluidFilterDisplayName(),in.getOriginalLine());
        String name=in.isAcceptsAnyFluid()?filter:fluids(in.getPossibleInputFluids(),filter);
        return new FluidInfo(name,in.getAmount(),in.getMaxAmount(),filter,in.getFluidMatchMode().name());
    }
    private static FluidInfo created(OutputScript out) {
        if (out==null || out.getResourceType()!=ResourceType.Fluid) return null;
        return new FluidInfo(fluids(out.getPossibleResultFluids(),out.getOriginalLine()),out.getAmount(),out.getMaxAmount(),"",out.getFluidMatchMode().name());
    }
    private static final Pattern OUTPUT_MAPPER=Pattern.compile("\\bmapper:([^\\s,]+)");
    private static final Pattern INPUT_MAPPERS=Pattern.compile("\\bmappers\\[([^]]+)]");

    private static Mapper mapper(CraftRecipe recipe,OutputScript out,List<IngredientInfo> inputs) {
        var mapper=out.getOutputMapper();
        var name=OUTPUT_MAPPER.matcher(out.getOriginalLine());
        boolean named=name.find();
        if (mapper==null) return named?new Mapper(List.of(),List.of(),null):null;
        if (!named && mapper.getEntrees().isEmpty()) return null;
        var rules=new ArrayList<Rule>();
        var ids=new HashSet<String>();
        for (var entry:mapper.getEntrees()) {
            if (entry==null || entry.result==null || entry.pattern.isEmpty() || entry.pattern.contains(null)) continue;
            String result=entry.result.getFullName();
            var pattern=entry.pattern.stream().map(Item::getFullName).toList();
            if (result==null || result.isBlank() || pattern.stream().anyMatch(id->id==null || id.isBlank())) continue;
            rules.add(new Rule(result,pattern));
            ids.addAll(pattern);
        }
        // B42 exposes the entries but not the mapper's registered input slots.
        var slots=new ArrayList<Integer>();
        if (named) for (int i=0;i<inputs.size();i++) {
            var names=INPUT_MAPPERS.matcher(recipe.getInputs().get(i).getOriginalLine());
            if (names.find() && Arrays.asList(names.group(1).split(";")).contains(name.group(1))) slots.add(i);
        }
        if (slots.isEmpty()) for (int i=0;i<inputs.size();i++) {
            var input=inputs.get(i);
            if (!input.keep() && !Collections.disjoint(ids,input.items())) slots.add(i);
        }
        // Null craft state bypasses matching and reads only the default entree in B42.
        var fallback=mapper.getOutputItem(null);
        return new Mapper(List.copyOf(slots),List.copyOf(rules),fallback==null?null:fallback.getFullName());
    }

    private static RecipeInfo craft(CraftRecipe r,Map<ItemTag,List<Item>> tags) {
        var inputs=new ArrayList<IngredientInfo>(); var outputs=new ArrayList<OutputInfo>(); var skills=new ArrayList<SkillReq>();
        for (var in:r.getInputs()) {
            List<String> ids=List.of(); String label="";
            float count=in.getAmount(),max=in.getMaxAmount();
            var amounts=new HashMap<String,Quantity>();
            var type=in.getResourceType();
            boolean conditional=type==ResourceType.Item && in.isAcceptsAnyItem() && r.hasLuaCall(CraftRecipe.LuaCall.OnTest);
            if (type==ResourceType.Item && !conditional) {
                var possible=in.getPossibleInputItems();
                var names=new StringJoiner(" / ");
                var samples=new ArrayList<Item>();
                for (var tag:in.getItemTags()) {
                    String key=tag.getTranslationName();
                    names.add(key);
                    // B42 normally expands the tags into the input cache. A cold tag lookup scans all items.
                    if (possible.isEmpty()) samples.addAll(tags.computeIfAbsent(tag,t->ScriptManager.instance.getItemsTag(t)));
                }
                label=names.toString();
                var alternatives=new LinkedHashSet<String>();
                // B42's name getters scan every cached ID. Pure tags and wildcards have no per-ID overrides.
                boolean byId=!possible.isEmpty() && !in.isAcceptsAnyItem() && (in.getItemTags().isEmpty() || !in.getItems().isEmpty());
                for (var item:possible.isEmpty()?samples:possible) {
                    String id=item.getFullName();
                    if (!alternatives.add(id)) continue;
                    float n=byId?in.getAmount(id):count,limit=byId?in.getMaxAmount(id):max;
                    boolean partial=in.isUsesPartialItem(item);
                    if (alternatives.size()==1) { count=n; max=limit; }
                    if (partial || n!=count || limit!=max) amounts.put(id,new Quantity(n,limit,partial));
                }
                ids=List.copyOf(alternatives);
            } else if (type==ResourceType.Fluid) {
                label=consumed(in).label();
            } else if (type==ResourceType.Energy && !in.getPossibleInputEnergies().isEmpty()) label=in.getPossibleInputEnergies().getFirst().getDisplayName();
            inputs.add(new IngredientInfo(ids,display(label,ids.isEmpty()?in.getOriginalLine():""),count,max,in.isKeep(),in.isDestroy(),type==ResourceType.Fluid,
                    Map.copyOf(amounts),conditional,consumed(in.getConsumeFromItemScript()),created(in.getCreateToItemScript())));
        }
        for (var out:r.getOutputs()) {
            var type=out.getResourceType();
            var map=type==ResourceType.Item?mapper(r,out,inputs):null;
            var results=new LinkedHashSet<String>();
            // Mapped results exist only on reachable input assignments in RecipeIndex.
            if (map==null && type==ResourceType.Item && out.getOutputMapper()!=null) {
                for (var item:out.getPossibleResultItems()) if (item!=null) results.add(item.getFullName());
            }
            var ids=List.copyOf(results);
            String label=type==ResourceType.Fluid?created(out).label():map==null && ids.isEmpty()?out.getOriginalLine():"";
            outputs.add(new OutputInfo(ids,label,out.getAmount(),out.getMaxAmount(),type==ResourceType.Fluid,
                    created(out.getCreateToItemScript()),map==null?Mapping.FIXED:Mapping.UNKNOWN,map));
        }
        for (int i=0;i<r.getRequiredSkillCount();i++) {
            var skill=r.getRequiredSkill(i); skills.add(new SkillReq(skill.getPerk().getName(),skill.getLevel()));
        }
        return new RecipeInfo(display(r.getTranslationName(),r.getName()),List.copyOf(inputs),List.copyOf(outputs),List.copyOf(skills),
                r.needToBeLearn(),!r.isInHandCraftCraft() && r.isAnySurfaceCraft(),r.requiresSpecificWorkstation()?String.join(" / ",r.getTags()):"",display(r.getCategory(),""));
    }
    private static String full(String id) { return id.contains(".")?id:"Base."+id; }
    private static RecipeInfo legacy(Recipe r) {
        var inputs=new ArrayList<IngredientInfo>(); var outputs=new ArrayList<OutputInfo>(); var skills=new ArrayList<SkillReq>();
        for (var source:r.getSource()) {
            var ids=source.getItems().stream().filter(id->!id.equals("Water")).map(ItemLookup::full).toList();
            boolean water=source.getItems().contains("Water");
            float count=source.getCount();
            inputs.add(new IngredientInfo(ids,water?Fluid.Get("Water").getTranslatedName():"",count,count,source.isKeep(),source.isDestroy(),false));
        }
        var results=new LinkedHashSet<>(r.getResults());
        if (r.getResult()!=null) results.add(r.getResult());
        for (var result:results) outputs.add(new OutputInfo(List.of(full(result.getFullType())),"",result.getCount(),result.getCount(),false));
        for (int i=0;i<r.getRequiredSkillCount();i++) {
            var skill=r.getRequiredSkill(i); skills.add(new SkillReq(skill.getPerk().getName(),skill.getLevel()));
        }
        return new RecipeInfo(display(r.getName(),r.getOriginalname()),List.copyOf(inputs),List.copyOf(outputs),List.copyOf(skills),false,false,
                display(r.getNearItem(),r.isRequiresWorkstation()?"*":""),"");
    }
}
