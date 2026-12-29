package io.github.xhthc.knoxquest.runtime;

import java.util.*;
import java.util.function.Supplier;
import java.util.function.Function;

/** Filled on the script thread and published as one snapshot. No game objects cross threads. */
public final class RecipeIndex {
    public record Quantity(float count,float max,boolean partial) {}
    public record FluidInfo(String label,float count,float max,String filter,String mode) {}
    public record IngredientInfo(List<String> items,String label,float count,float max,boolean keep,boolean destroy,boolean fluid,
                                 Map<String,Quantity> amounts,boolean conditional,FluidInfo consumed,FluidInfo created) {
        public IngredientInfo(List<String> items,String label,float count,float max,boolean keep,boolean destroy,boolean fluid) {
            this(items,label,count,max,keep,destroy,fluid,Map.of(),false,null,null);
        }
        public Quantity amount(String id) {
            var value=id==null?null:amounts.get(id);
            return value==null?new Quantity(count,max,false):value;
        }
        private IngredientInfo select(String id) {
            var q=amount(id);
            return new IngredientInfo(List.of(id),"",q.count,q.max,keep,destroy,fluid,
                    q.partial?Map.of(id,q):Map.of(),conditional,consumed,created);
        }
    }
    public enum Mapping { FIXED, MATCHED, DEFAULT, UNKNOWN }
    record Rule(String result,List<String> pattern) {}
    record Mapper(List<Integer> slots,List<Rule> rules,String fallback) {}
    public record OutputInfo(List<String> items,String label,float count,float max,boolean fluid,
                             FluidInfo created,Mapping mapping,Mapper mapper) {
        public OutputInfo(List<String> items,String label,float count,float max,boolean fluid) {
            this(items,label,count,max,fluid,null,Mapping.FIXED,null);
        }
        private OutputInfo select(String result,Mapping branch) {
            return new OutputInfo(result==null?List.of():List.of(result),label,count,max,fluid,created,branch,null);
        }
    }
    public record SkillReq(String name,int level) {}
    public record RecipeInfo(String name,List<IngredientInfo> inputs,List<OutputInfo> outputs,List<SkillReq> skills,
                             boolean learn,boolean surface,String workstation,String category) {
        private RecipeInfo view(List<IngredientInfo> in,List<OutputInfo> out) {
            return new RecipeInfo(name,List.copyOf(in),List.copyOf(out),skills,learn,surface,workstation,category);
        }
    }
    public record LootSpotInfo(String key,double weight) {
        private static final Map<String,List<String>> CATEGORIES=Map.ofEntries(
                Map.entry("Garage",List.of("garage")),Map.entry("Mechanic",List.of("cratemechanic","mechanic","autoshop")),
                Map.entry("Tools",List.of("toolstore","hardware","cratetool")),Map.entry("Storage",List.of("storage","warehouse","selfstorage")),
                Map.entry("Kitchen",List.of("kitchen","cratekitchen")),Map.entry("Medical",List.of("medical","hospital","pharmacy","clinic","cratemedical")),
                Map.entry("Police",List.of("police")),Map.entry("Army",List.of("army","military")),Map.entry("Grocery",List.of("gigamart","grocery","supermarket")),
                Map.entry("Camping",List.of("camping","hunting")),Map.entry("Vehicle",List.of("vehicle:")),Map.entry("Books",List.of("bookstore","library")),
                Map.entry("Bathroom",List.of("bathroom")),Map.entry("School",List.of("school")),Map.entry("Office",List.of("office")),
                Map.entry("Canned",List.of("bag_foodcanned")),Map.entry("FoodCache",List.of("foodcache")),Map.entry("BreakRoom",List.of("breakroom")),
                Map.entry("Derelict",List.of("derelicthouse")),Map.entry("Shelter",List.of("all:shelter")),Map.entry("Trash",List.of("bag_trashbag")),
                Map.entry("Closet",List.of("closet")),Map.entry("FirstAid",List.of("firstaidkit")),Map.entry("Toolbox",List.of("toolbox","toolroll","bag_breakdownbag")),
                Map.entry("CarSupply",List.of("carsupply")),Map.entry("GasStore",List.of("gasstore")),Map.entry("Fire",List.of("firestorage","firedept")));
        public String location(Function<String,String> translate) {
            if (key.equals("KitchenCannedFood") || key.equals("KitchenDishes") || key.equals("KitchenPots"))
                return translate.apply("Kitchen")+" · "+translate.apply(key.substring(7));
            String lower=key.toLowerCase(Locale.ROOT);
            for (var category:CATEGORIES.entrySet()) for (String prefix:category.getValue())
                if (lower.startsWith(prefix)) return translate.apply(category.getKey());
            return humanize(key);
        }
        private static final java.util.regex.Pattern HUMANIZE_SPLIT=java.util.regex.Pattern.compile("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])");
        public static String humanize(String key) {
            return HUMANIZE_SPLIT.matcher(key).replaceAll(" ").replace('_',' ').replace(":"," / ");
        }
    }

    private final Map<String,List<RecipeInfo>> recipesByOutputItem=new HashMap<>(),usesByInputItem=new HashMap<>();
    private int indexed,skipped;

    public static List<String> matches(List<String> explicit,Iterable<String> tagged) {
        var ids=new LinkedHashSet<>(explicit);
        for (String id:tagged) {
            if (ids.size()>=256) break;
            ids.add(id);
        }
        return List.copyOf(ids);
    }

    public static <T> String alternatives(List<T> values,Function<T,String> name) {
        int shown=Math.min(4,values.size());
        var text=new StringJoiner(" / ");
        for (int i=0;i<shown;i++) {
            String s=name.apply(values.get(i));
            if (s.length()>32) s=s.substring(0,Character.isHighSurrogate(s.charAt(30))?30:31)+"…";
            text.add(s);
        }
        return text+(shown<values.size()?" (+"+(values.size()-shown)+")":"");
    }

    private static boolean invalid(FluidInfo fluid) {
        return fluid!=null && (!Float.isFinite(fluid.count) || !Float.isFinite(fluid.max));
    }

    public void add(Supplier<RecipeInfo> parse) {
        try {
            var recipe=parse.get();
            if (recipe.name()==null || recipe.name().isBlank()) { skipped++; return; }
            var inputs=new HashSet<String>(); var outputs=new HashSet<String>();
            for (var input:recipe.inputs()) {
                if (!Float.isFinite(input.count) || !Float.isFinite(input.max) || invalid(input.consumed) || invalid(input.created)) { skipped++; return; }
                for (var q:input.amounts.values()) if (!Float.isFinite(q.count) || !Float.isFinite(q.max)) { skipped++; return; }
                inputs.addAll(input.items());
            }
            for (var output:recipe.outputs()) {
                if (!Float.isFinite(output.count) || !Float.isFinite(output.max) || invalid(output.created)) { skipped++; return; }
                outputs.addAll(output.items());
            }
            if (inputs.isEmpty() && outputs.isEmpty()) { skipped++; return; }
            if (recipe.outputs.stream().anyMatch(o->o.mapper!=null)) {
                var views=new ArrayList<View>();
                project(recipe,inputs,outputs,views);
                for (var view:views) publish(view.recipe,view.uses,view.results);
            } else publish(recipe,inputs,outputs);
            indexed++;
        } catch (Throwable brokenScript) { skipped++; }
    }

    private void publish(RecipeInfo recipe,Set<String> uses,Set<String> results) {
        for (String id:uses) usesByInputItem.computeIfAbsent(id,k->new ArrayList<>()).add(recipe);
        for (String id:results) recipesByOutputItem.computeIfAbsent(id,k->new ArrayList<>()).add(recipe);
    }

    private record View(RecipeInfo recipe,Set<String> uses,Set<String> results) {}

    // Join co-products by actual input assignments, never by row number or a product of independent maps.
    @SuppressWarnings("unchecked")
    private static void project(RecipeInfo recipe,Set<String> inputs,Set<String> outputs,List<View> views) {
        var rows=new LinkedHashMap<Map<Integer,String>,Map<Integer,Set<String>>>();
        var partial=new HashMap<Integer,Set<Map<Integer,String>>>();
        Set<String>[] inputSets=new Set[recipe.inputs.size()];
        int budget=16384;
        for (int i=0;i<recipe.outputs.size();i++) {
            var mapper=recipe.outputs.get(i).mapper;
            if (mapper==null) continue;
            for (int slot:mapper.slots) {
                if (inputSets[slot]==null) inputSets[slot]=new HashSet<>(recipe.inputs.get(slot).items);
            }
            for (var rule:mapper.rules) {
                if (rule.pattern.size()>mapper.slots.size() || rule.pattern.isEmpty()) continue;
                var matches=new LinkedHashSet<Map<Integer,String>>();
                budget=match(inputSets,mapper.slots,rule.pattern,new HashMap<>(),matches,budget);
                if (rule.pattern.size()<mapper.slots.size()) partial.computeIfAbsent(i,k->new LinkedHashSet<>()).addAll(matches);
                for (var choice:matches) rows.computeIfAbsent(choice,k->new HashMap<>())
                        .computeIfAbsent(i,k->new LinkedHashSet<>()).add(rule.result);
            }
            if (mapper.slots.size()==1) {
                int slot=mapper.slots.getFirst();
                for (String id:recipe.inputs.get(slot).items) rows.computeIfAbsent(Map.of(slot,id),k->new HashMap<>());
            }
        }
        // Spend only the remaining budget on defaults, within one mapper at a time.
        for (int i=0;i<recipe.outputs.size() && budget>0;i++) {
            var mapper=recipe.outputs.get(i).mapper;
            if (mapper==null || mapper.fallback==null || mapper.slots.size()<2 || mapper.slots.size()>64) continue;
            budget=defaults(recipe.inputs,mapper.slots,new HashMap<>(),partial.getOrDefault(i,Set.of()),rows,budget);
        }
        for (var row:rows.entrySet()) {
            var choice=row.getKey();
            var in=new ArrayList<>(recipe.inputs);
            choice.forEach((slot,id)->in.set(slot,in.get(slot).select(id)));
            var out=new ArrayList<>(recipe.outputs);
            var uses=new HashSet<>(choice.values());
            inputs.removeAll(uses);
            var results=new HashSet<String>();
            for (int i=0;i<out.size();i++) {
                var o=out.get(i);
                if (o.mapper==null) continue;
                var ids=row.getValue().get(i);
                // A second output may depend on just a subset of this row's selected inputs.
                if (ids==null && o.mapper.slots.size()<choice.size()) {
                    var subset=new HashMap<>(choice);
                    subset.keySet().retainAll(o.mapper.slots);
                    var related=rows.get(subset);
                    if (related!=null) ids=related.get(i);
                }
                String fallback=choice.keySet().containsAll(o.mapper.slots)?o.mapper.fallback:null;
                // A co-product can select more slots than this output's matching rule.
                if (ids==null) for (var pattern:partial.getOrDefault(i,Set.of())) {
                    if (--budget<0) { fallback=null; break; }
                    if (choice.entrySet().containsAll(pattern.entrySet())) { ids=rows.get(pattern).get(i); break; }
                }
                if (ids!=null) row.getValue().put(i,ids);
                if (ids!=null && ids.size()==1) out.set(i,o.select(ids.iterator().next(),Mapping.MATCHED));
                else if (ids==null && fallback!=null) out.set(i,o.select(fallback,Mapping.DEFAULT));
                else out.set(i,o.select(null,Mapping.UNKNOWN));
                results.addAll(out.get(i).items);
            }
            boolean ambiguous=false;
            for (var entry:row.getValue().entrySet()) if (entry.getValue().size()>1) {
                ambiguous=true;
                int i=entry.getKey();
                for (String id:entry.getValue()) {
                    var variant=new ArrayList<>(out);
                    variant.set(i,out.get(i).select(id,Mapping.MATCHED));
                    var products=new HashSet<>(results);
                    products.add(id);
                    views.add(new View(recipe.view(in,variant),uses,products));
                }
            }
            if (!ambiguous) views.add(new View(recipe.view(in,out),uses,results));
        }
        // A common tool or fixed by-product alone does not determine the mapped result.
        if (!inputs.isEmpty() || !outputs.isEmpty()) {
            var out=new ArrayList<>(recipe.outputs);
            for (int i=0;i<out.size();i++) {
                var o=out.get(i);
                if (o.mapper==null) continue;
                out.set(i,o.select(null,Mapping.UNKNOWN));
            }
            views.add(new View(recipe.view(recipe.inputs,out),inputs,outputs));
        }
    }

    private static int defaults(List<IngredientInfo> inputs,List<Integer> slots,Map<Integer,String> choice,
                                Set<Map<Integer,String>> partial,Map<Map<Integer,String>,Map<Integer,Set<String>>> rows,int budget) {
        if (choice.size()==slots.size()) {
            // A shorter rule may already determine the output without the other slots.
            for (var pattern:partial) {
                if (--budget<=0 || choice.entrySet().containsAll(pattern.entrySet())) return budget;
            }
            rows.computeIfAbsent(Map.copyOf(choice),k->new HashMap<>());
            return budget;
        }
        int slot=slots.get(choice.size());
        for (String id:inputs.get(slot).items) {
            if (--budget<=0) break;
            choice.put(slot,id);
            budget=defaults(inputs,slots,choice,partial,rows,budget);
            choice.remove(slot);
        }
        return budget;
    }

    // A pattern consumes distinct slots. Bound work even for malformed, heavily overlapping declarations.
    private static int match(Set<String>[] inputSets,List<Integer> slots,List<String> pattern,Map<Integer,String> choice,
                             Set<Map<Integer,String>> matches,int budget) {
        if (choice.size()==pattern.size()) { matches.add(Map.copyOf(choice)); return budget; }
        if (choice.size()>=64) throw new IllegalArgumentException("Mapper pattern too deep");
        String id=pattern.get(choice.size());
        for (int slot:slots) {
            if (--budget<0) throw new IllegalArgumentException("Ambiguous mapper pattern");
            if (choice.containsKey(slot) || !inputSets[slot].contains(id)) continue;
            choice.put(slot,id);
            budget=match(inputSets,slots,pattern,choice,matches,budget);
            choice.remove(slot);
        }
        return budget;
    }

    public int indexedRecipes() { return indexed; }
    public int skippedRecipes() { return skipped; }
    public List<RecipeInfo> recipes(String id) { return recipesByOutputItem.getOrDefault(id,List.of()); }
    public List<RecipeInfo> uses(String id) { return usesByInputItem.getOrDefault(id,List.of()); }
}
