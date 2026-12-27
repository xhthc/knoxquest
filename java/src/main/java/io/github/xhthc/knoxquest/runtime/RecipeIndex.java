package io.github.xhthc.knoxquest.runtime;

import java.util.*;
import java.util.function.Supplier;
import java.util.function.Function;

/** Filled on the script thread and published as one snapshot. No game objects cross threads. */
public final class RecipeIndex {
    public record IngredientInfo(List<String> items,String label,float count,float max,boolean keep,boolean destroy,boolean fluid) {}
    public record OutputInfo(List<String> items,String label,float count,float max,boolean fluid) {}
    public record SkillReq(String name,int level) {}
    public record RecipeInfo(String name,List<IngredientInfo> inputs,List<OutputInfo> outputs,List<SkillReq> skills,
                             boolean learn,boolean surface,String workstation,String category) {}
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
        public static String humanize(String key) {
            return key.replaceAll("(?<=[a-z0-9])(?=[A-Z])|(?<=[A-Z])(?=[A-Z][a-z])"," ").replace('_',' ').replace(":"," / ");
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

    public void add(Supplier<RecipeInfo> parse) {
        try {
            var recipe=parse.get();
            if (recipe.name()==null || recipe.name().isBlank()) { skipped++; return; }
            var inputs=new HashSet<String>(); var outputs=new HashSet<String>();
            for (var input:recipe.inputs()) {
                if (!Float.isFinite(input.count()) || !Float.isFinite(input.max())) { skipped++; return; }
                inputs.addAll(input.items());
            }
            for (var output:recipe.outputs()) {
                if (!Float.isFinite(output.count()) || !Float.isFinite(output.max())) { skipped++; return; }
                outputs.addAll(output.items());
            }
            if (inputs.isEmpty() && outputs.isEmpty()) { skipped++; return; }
            for (String id:inputs) usesByInputItem.computeIfAbsent(id,k->new ArrayList<>()).add(recipe);
            for (String id:outputs) recipesByOutputItem.computeIfAbsent(id,k->new ArrayList<>()).add(recipe);
            indexed++;
        } catch (Throwable brokenScript) { skipped++; }
    }

    public int indexedRecipes() { return indexed; }
    public int skippedRecipes() { return skipped; }
    public List<RecipeInfo> recipes(String id) { return recipesByOutputItem.getOrDefault(id,List.of()); }
    public List<RecipeInfo> uses(String id) { return usesByInputItem.getOrDefault(id,List.of()); }
}
