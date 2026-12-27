package io.github.xhthc.knoxquest.runtime;

import io.github.xhthc.knoxquest.runtime.RecipeIndex.*;
import java.util.*;
import java.util.concurrent.*;
import zombie.characters.skills.PerkFactory;
import zombie.core.Translator;
import zombie.entity.components.fluids.Fluid;
import zombie.entity.components.resources.ResourceType;
import zombie.scripting.ScriptManager;
import zombie.scripting.entity.components.crafting.CraftRecipe;
import zombie.scripting.objects.*;

/** One session. Only poll() and its callees touch the game's recipe and skill registries. */
public final class ItemLookup {
    public static volatile ItemLookup current=new ItemLookup();
    private final Map<String,String> names=new ConcurrentHashMap<>();
    private final Map<String,List<LootSpotInfo>> loot=new ConcurrentHashMap<>();
    private final Queue<String> requests=new ArrayBlockingQueue<>(64),labels=new ArrayBlockingQueue<>(128);
    private final Set<String> pending=ConcurrentHashMap.newKeySet();
    private volatile RecipeIndex recipes;
    private volatile boolean requested;
    private long nextLoot,nextBuild;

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
        if (requested && recipes==null && (nextBuild==0 || now-nextBuild>=0)) {
            nextBuild=now+1_000_000_000L;
            try {
                var scripts=ScriptManager.instance;
                if (scripts!=null && !scripts.getAllItems().isEmpty()) recipes=build(scripts);
            } catch (Throwable loading) { /* Try again after script loading. */ }
        }
        if (nextLoot!=0 && now-nextLoot<0) return null;
        String id=requests.poll();
        if (id!=null) nextLoot=now+100_000_000L;
        return id;
    }

    public void receive(String id,String data) {
        if (id==null || !pending.contains(id)) return;
        var spots=new ArrayList<LootSpotInfo>();
        if (data!=null && data.length()<=4096) for (String line:data.split("\n",11)) {
            int i=line.indexOf('\t');
            if (i<=0 || i>256) continue;
            try {
                double weight=Double.parseDouble(line.substring(i+1));
                if (Double.isFinite(weight) && weight>0) spots.add(new LootSpotInfo(line.substring(0,i),weight));
            } catch (NumberFormatException ignored) { }
            if (spots.size()==10) break;
        }
        loot.put(id,List.copyOf(spots));
        pending.remove(id);
    }

    private static RecipeIndex build(ScriptManager scripts) {
        var index=new RecipeIndex();
        var tags=new HashMap<ItemTag,List<String>>();
        for (var recipe:scripts.getAllCraftRecipes()) index.add(()->craft(recipe,tags));
        for (var recipe:scripts.getAllRecipes()) index.add(()->legacy(recipe));
        return index;
    }
    private static String display(String value,String fallback) { return value==null || value.isBlank()?fallback:value; }
    private static String fluids(List<Fluid> fluids,String fallback) {
        if (fluids==null || fluids.isEmpty()) return fallback;
        return RecipeIndex.alternatives(fluids,f->display(f.getTranslatedName(),f.getFluidTypeString()));
    }
    private static RecipeInfo craft(CraftRecipe r,Map<ItemTag,List<String>> tags) {
        var inputs=new ArrayList<IngredientInfo>(); var outputs=new ArrayList<OutputInfo>(); var skills=new ArrayList<SkillReq>();
        for (var in:r.getInputs()) {
            List<String> ids=List.of(); String label="";
            var type=in.getResourceType();
            if (type==ResourceType.Item) {
                var possible=in.getPossibleInputItems();
                var names=new StringJoiner(" / ");
                var samples=new ArrayList<String>();
                for (var tag:in.getItemTags()) {
                    String key=tag.getTranslationName();
                    names.add(key);
                    // B42 normally expands the tags into the input cache. A cold tag lookup scans all items.
                    if (possible.isEmpty() && samples.size()<256) samples.addAll(tags.computeIfAbsent(tag,t->ScriptManager.instance.getItemsTag(t)
                            .stream().limit(256).map(Item::getFullName).toList()));
                }
                label=names.toString();
                ids=RecipeIndex.matches(possible.stream().limit(in.getItemTags().isEmpty()?Long.MAX_VALUE:256).map(Item::getFullName).toList(),samples);
            } else if (type==ResourceType.Fluid) {
                label=in.isAcceptsAnyFluid()?in.getInputFluidFilterDisplayName():fluids(in.getPossibleInputFluids(),in.getInputFluidFilterDisplayName());
            } else if (type==ResourceType.Energy && !in.getPossibleInputEnergies().isEmpty()) label=in.getPossibleInputEnergies().getFirst().getDisplayName();
            inputs.add(new IngredientInfo(ids,display(label,ids.isEmpty()?in.getOriginalLine():""),in.getAmount(),in.getMaxAmount(),in.isKeep(),in.isDestroy(),type==ResourceType.Fluid));
        }
        for (var out:r.getOutputs()) {
            var type=out.getResourceType();
            var ids=type==ResourceType.Item && out.getOutputMapper()!=null?out.getPossibleResultItems().stream().map(Item::getFullName).distinct().toList():List.<String>of();
            String label=type==ResourceType.Fluid?fluids(out.getPossibleResultFluids(),out.getOriginalLine()):ids.isEmpty()?out.getOriginalLine():"";
            outputs.add(new OutputInfo(ids,label,out.getAmount(),out.getMaxAmount(),type==ResourceType.Fluid));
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
